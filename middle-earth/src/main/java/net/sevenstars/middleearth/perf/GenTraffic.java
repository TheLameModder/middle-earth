package net.sevenstars.middleearth.perf;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ChunkTicketType;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.ChunkPos;
import net.sevenstars.middleearth.MiddleEarth;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.lang.management.MemoryUsage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Air traffic control for parallel world generation in the Middle-earth dimension.
 * <ul>
 * <li>Claims: a step claims every chunk it may write (features: the 3x3 around it) and starts only when none of them is
 * claimed, so no two steps ever write the same chunk at once.</li>
 * <li>Priority: waiting steps start nearest-player first, later steps before earlier ones (finishing a chunk beats
 * starting one), and every 2 s of waiting counts as one chunk closer, so nothing waits forever.</li>
 * <li>Lanes: how many steps run at once follows the server every half second, on a timer of its own so it keeps
 * following while the server thread is blocked. Lanes open while work waits and ticks are on time; they close when ticks
 * run late, chunk saves pile up or the garbage collector is busy, handing those cores back. While the server thread is
 * parked waiting for chunks (see ChunkWait) no gameplay runs and every lane opens, unless memory is tight; the moment it
 * resumes, the normal width applies again.</li>
 * <li>Shares: while other kinds wait, no one kind of step may hold more than 3/4 of the lanes, so the costliest kind
 * (features) can't starve the cheap steps that feed it.</li>
 * <li>Lookahead: for players on the move, chunks just past view distance along their heading are requested early, but
 * only while the heap has room: every lookahead chunk stays loaded for a few seconds.</li>
 * </ul>
 * A full old generation after GC (over 90%) halves the lanes as a last guard; over 75% also makes unloading catch up
 * sooner (see ServerChunkLoadingManagerMixin). A step stuck past 60 s is seen to (see sweepStuck), so one lost step
 * can't hold a lane for good. -Dmiddleearth.genStats=true logs every 10 s.
 */
public final class GenTraffic {
    public static ChunkTicketType LOOKAHEAD;
    /** Held 20 s: where a player is about to arrive (respawn point at death, fast-travel destination at departure). */
    public static ChunkTicketType ARRIVAL;

    /** Lets the server thread wait for /forceload chunks with the whole batch already queued (see ForceloadPrefetchMixin). */
    public static ChunkTicketType PREFETCH;

    public static void init() {
        PREFETCH = Registry.register(Registries.TICKET_TYPE, Identifier.of(MiddleEarth.MOD_ID, "prefetch"),
                new ChunkTicketType(100L, ChunkTicketType.FOR_LOADING));
        ChunkWait.register();
        DirectZlib.register();
        SaveLanes.register();
        ShutdownWatchdog.register();
        StopDiagnostics.register();
        ServerThreadCheck.register();
        ServerCounters.register();
        HolderStats.register();
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(server -> ForceloadPrefetch.forget());
        // the timer steers the compress lanes always, and the generation lanes with the wide controller
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STARTED.register(server -> startTimer());
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPING.register(server -> stopTimer());
        LOOKAHEAD = Registry.register(Registries.TICKET_TYPE, Identifier.of(MiddleEarth.MOD_ID, "lookahead"),
                new ChunkTicketType(60L, ChunkTicketType.FOR_LOADING));
        ARRIVAL = Registry.register(Registries.TICKET_TYPE, Identifier.of(MiddleEarth.MOD_ID, "arrival"),
                new ChunkTicketType(400L, ChunkTicketType.FOR_LOADING));
    }

    /** Starts loading the land around pos now, ahead of a player who will arrive there in a few seconds. Main thread. */
    /** Whether an arrival ticket was added: none once the server is stopping. */
    public static boolean preloadArrival(ServerWorld world, net.minecraft.util.math.BlockPos pos) {
        if (ServerStop.stopping(world.getServer())) return false;
        world.getChunkManager().addTicket(ARRIVAL, new ChunkPos(pos), 2);
        return true;
    }

    // past 16 more lanes only add lock and memory pressure: the region files, the light engine and the main thread's
    // chunk hand-off don't scale with them
    private static final int CORES = Math.min(16, Runtime.getRuntime().availableProcessors());
    private static final int MAX_LANES = Math.max(2, CORES);
    private static final int MIN_LANES = Math.max(1, CORES / 4);
    private static final double LATE_TICK_MS = 45.0;
    private static final boolean STATS = Boolean.getBoolean("middleearth.genStats");
    private static final boolean LOOKAHEAD_ON = PerfSettings.flag("lookahead", true);
    // off: lanes retune from the world tick only and never widen during a chunk wait, as before
    public static final boolean WIDE = PerfSettings.genWaitWide();
    // a shorter wait (an entity crossing into an unloaded chunk) changes nothing
    private static final long PARK_MS = 100;
    private static final long RETUNE_MS = 500;
    private static java.util.concurrent.ScheduledExecutorService timer;
    // G1/Parallel "Old Gen", generational ZGC "Old Generation", Serial "Tenured Gen"; non-generational ZGC and
    // Shenandoah have no old pool, and are read as the whole heap after GC instead
    private static final MemoryPoolMXBean OLD_GEN = ManagementFactory.getMemoryPoolMXBeans().stream()
            .filter(pool -> pool.getType() == MemoryType.HEAP && pool.isCollectionUsageThresholdSupported()
                    && (pool.getName().contains("Old") || pool.getName().contains("Tenured")))
            .findFirst().orElse(null);

    private static final Comparator<GenJob> ORDER = Comparator.comparingLong((GenJob job) -> job.key).thenComparingLong(job -> job.seq);

    // a step queued or running past this is stuck: a queued one is executed again, a running one gives its lane back
    private static final long STUCK_NANOS = 60_000_000_000L;
    // while the server stops, a step queued this long is run on a thread of its own, since the idle pool lost it
    private static final long STOP_STUCK_NANOS = 5_000_000_000L;
    private static final long STUCK_REPORT_NANOS = 30_000_000_000L;
    private static final int DESCRIBED_JOBS = 8;

    private final Executor executor;
    private final LongOpenHashSet claimed = new LongOpenHashSet();
    private final TreeSet<GenJob> waiting = new TreeSet<>(ORDER);
    // dispatched and not yet finished: at most the lanes plus the released steps
    private final List<GenJob> active = new ArrayList<>();
    // released steps still running: each keeps its claims but holds no lane
    private int overdue;
    private long nextStuckReport;
    private boolean stuckReported, refusalLogged;
    private volatile LongSupplier clock = System::nanoTime;
    private final int[] waitingByKind = new int[64];
    private final int[] runningByKind = new int[64];
    private final long[] costNanos = new long[64];
    private final long[] doneByKind = new long[64];
    // genStats only: the step whose work runs on this thread, so a step it submits is one deeper
    private static final ThreadLocal<GenJob> WORK_HERE = new ThreadLocal<>();
    // genStats only: the deepest nested step submitted, by the lanes open at the time, over the whole run
    private final int[] deepestAtLanes = new int[MAX_LANES + 1];
    private int running;
    private long seq;
    // when a step last started and last finished, so a stuck lane shows in describeAll
    private long lastStartNanos, lastFinishNanos;
    private volatile int lanes = Math.max(MIN_LANES, CORES / 2);
    // the width while the server thread is parked in a chunk wait
    private volatile int wideLanes = MAX_LANES;
    private volatile boolean late, savesBehind;
    private final GcWatch.Window gcWindow = new GcWatch.Window();
    private volatile double gcShare;
    // most lanes in use at once since the last reset; read by tests
    private volatile int peakLanes;
    private final IntSupplier savesInFlight;
    private final int saveLimit;
    private volatile long[] players = new long[0];
    private static volatile boolean memoryTight, heldChunksTight;
    // old gen after a collection past which queued unloads, each holding its chunk, are kept to the lower backlog
    private static final double HELD_CHUNKS_OLD_GEN = 0.60;

    public static boolean memoryTight() {
        return memoryTight;
    }

    /** Whether the lane timer runs, so SaveLanes acts on its signals. */
    public static synchronized boolean laneTimerRunning() {
        return timer != null;
    }

    /** Old gen past 60% after its last collection, sampled with the lane retune (every 500 ms): see UnloadPacing. */
    public static boolean heldChunksTight() {
        return heldChunksTight;
    }

    private int ticks;
    private final Map<UUID, double[]> motion = new HashMap<>(); // last chunk x, z, smoothed dx, dz per half second
    private int lookaheadTickets;

    // every live instance (one per Middle-earth world), read by the core budget
    private static final java.util.Set<GenTraffic> ALL = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    // Distance classes for the core budget: near (a player is waiting on it, including the ring its neighbours need),
    // ahead (lookahead and the edge just past it) and far (pre-generation and anything else nobody is near).
    public static final int NEAR = 0, AHEAD = 1, FAR = 2;
    private static final java.util.concurrent.atomic.AtomicIntegerArray CLASS_RUNNING = new java.util.concurrent.atomic.AtomicIntegerArray(3);
    // permits per class from the core budget, or null while it only watches (then lanes tune themselves as before)
    private static volatile int[] permits;
    private volatile int viewDistance = 12;
    private volatile int[] waitingByClass = new int[3];

    /** From the core budget: how many steps of each distance class may run at once; null hands control back. */
    public static void permits(int[] byClass) {
        permits = byClass;
    }

    private int classOf(GenJob job) {
        // the server thread is waiting on these steps itself, so they are urgent whoever is near
        if (WIDE && ChunkWait.parkedFor(PARK_MS)) return NEAR;
        return classFor(nearestPlayer(job.x, job.z), viewDistance, job.kind);
    }

    // how far out from a finished chunk each step must be done, by target status index, from the game's own
    // generation dependencies (structure starts reach furthest: references read every start within 8 chunks)
    private static volatile int[] reach;

    private static int reach(int kind) {
        int[] r = reach;
        if (r == null) {
            java.util.List<net.minecraft.world.chunk.ChunkStatus> all = net.minecraft.world.chunk.ChunkStatus.createOrderedList();
            net.minecraft.world.chunk.ChunkGenerationStep full = net.minecraft.world.chunk.ChunkGenerationSteps.GENERATION
                    .get(net.minecraft.world.chunk.ChunkStatus.FULL);
            r = new int[all.size()];
            for (net.minecraft.world.chunk.ChunkStatus s : all) r[s.getIndex()] = Math.max(0, full.getAdditionalLevel(s));
            reach = r;
        }
        int widest = 0;
        for (int v : r) widest = Math.max(widest, v);
        return kind >= 0 && kind < r.length ? r[kind] : widest;
    }

    /**
     * A step's distance class from its chunk's distance to the nearest player (in chunks), the view distance and the
     * step's target status index. Near reaches as far as that step is needed for every chunk in view to finish (the
     * game's dependency reach for the status, plus one chunk for the loaded edge), so the edge of view never waits on
     * a squeezed class; ahead is the next 9 chunks out, where lookahead asks; far is anything beyond.
     */
    public static int classFor(long distance, int view, int kind) {
        int near = view + 1 + reach(kind);
        return distance <= near ? NEAR : distance <= near + 9 ? AHEAD : FAR;
    }

    public GenTraffic(Executor executor, IntSupplier savesInFlight, int saveLimit) {
        this.executor = executor;
        this.savesInFlight = savesInFlight;
        this.saveLimit = saveLimit;
        synchronized (ALL) {
            ALL.add(this);
        }
    }

    /**
     * Summed over every world: steps running, steps waiting, lanes open, saves in flight, save limit; then steps running
     * by distance class (near, ahead, far) and steps waiting by distance class.
     */
    public static int[] totals() {
        int[] t = new int[11];
        synchronized (ALL) {
            for (GenTraffic g : ALL) {
                synchronized (g) {
                    t[0] += g.running;
                    t[1] += g.waiting.size();
                }
                t[2] += g.lanes;
                t[3] += g.savesInFlight.getAsInt();
                t[4] = Math.max(t[4], g.saveLimit);
                // the per-class split comes from the world tick, which doesn't run while the server thread is parked
                // in a chunk wait; everything queued then is what it waits for
                if (WIDE && ChunkWait.parkedFor(PARK_MS)) {
                    synchronized (g) {
                        t[8 + NEAR] += g.waiting.size();
                    }
                    continue;
                }
                int[] w = g.waitingByClass;
                for (int c = 0; c < 3; c++) t[8 + c] += w[c];
            }
        }
        for (int c = 0; c < 3; c++) t[5 + c] = CLASS_RUNNING.get(c);
        return t;
    }

    public static int maxLanes() {
        return MAX_LANES;
    }

    /** One line per world for diagnostics: lanes, steps running and waiting, seconds since a step last started and finished. */
    public static String describeAll() {
        StringBuilder out = new StringBuilder();
        long now = System.nanoTime();
        synchronized (ALL) {
            for (GenTraffic g : ALL) {
                synchronized (g) {
                    out.append(out.isEmpty() ? "" : "; ").append("lanes ").append(g.lanes).append(", running ").append(g.running)
                            .append(", waiting ").append(g.waiting.size()).append(", claimed ").append(g.claimed.size())
                            .append(", last start ").append(g.lastStartNanos == 0 ? "never" : (now - g.lastStartNanos) / 1_000_000_000L + " s ago")
                            .append(", last finish ").append(g.lastFinishNanos == 0 ? "never" : (now - g.lastFinishNanos) / 1_000_000_000L + " s ago")
                            .append(", overdue ").append(g.overdue);
                    g.describeOldest(out, g.clock.getAsLong());
                }
            }
        }
        return out.isEmpty() ? "no generation traffic" : out.toString();
    }

    /** Runs work on the pool once its claim is free and a lane opens; the returned future completes with work's result. */
    @SuppressWarnings("unchecked")
    public <T> CompletableFuture<T> submit(int kind, int x, int z, int radius, Supplier<CompletableFuture<T>> work) {
        CompletableFuture<Object> result = new CompletableFuture<>();
        long key = (nearestPlayer(x, z) - 2L * kind) * 1000L + System.currentTimeMillis() / 2;
        GenJob parent = STATS ? WORK_HERE.get() : null;
        int depth = parent != null ? parent.depth + 1 : 0;
        synchronized (this) {
            waiting.add(new GenJob(kind, x, z, radius, key, seq++, depth, work, result));
            waitingByKind[kind]++;
            if (depth > 0) {
                int open = Math.min(openLanes(), MAX_LANES);
                if (depth > deepestAtLanes[open]) deepestAtLanes[open] = depth;
            }
        }
        dispatch();
        return (CompletableFuture<T>) result;
    }

    private int openLanes() {
        return WIDE && ChunkWait.parkedFor(PARK_MS) ? Math.max(lanes, wideLanes) : lanes;
    }

    /** The most lanes in use at once since the last call. */
    public int takePeakLanes() {
        int p = peakLanes;
        peakLanes = 0;
        return p;
    }

    public int lanes() {
        return lanes;
    }

    private void dispatch() {
        List<GenJob> start = null;
        synchronized (this) {
            int open = openLanes();
            if (running >= open || waiting.isEmpty()) return;
            int share = Math.max(1, open * 3 / 4);
            List<GenJob> blocked = new ArrayList<>();
            int scanned = 0;
            for (Iterator<GenJob> it = waiting.iterator(); it.hasNext() && running < open && scanned++ < 256; ) {
                GenJob job = it.next();
                if (runningByKind[job.kind] >= share && waiting.size() > waitingByKind[job.kind]) continue;
                int[] p = permits;
                int cls = classOf(job);
                if (p != null && CLASS_RUNNING.get(cls) >= p[cls]) continue;
                // a job may not take chunks that an earlier, blocked job is waiting for
                if (overlapsAny(job, blocked) || !tryClaim(job)) {
                    if (job.radius > 0) blocked.add(job);
                    continue;
                }
                it.remove();
                waitingByKind[job.kind]--;
                runningByKind[job.kind]++;
                running++;
                lastStartNanos = System.nanoTime();
                if (running > peakLanes) peakLanes = running;
                job.cls = cls;
                job.dispatchedNanos = clock.getAsLong();
                active.add(job);
                CLASS_RUNNING.incrementAndGet(cls);
                if (start == null) start = new ArrayList<>();
                start.add(job);
            }
        }
        if (start != null) for (GenJob job : start) execute(job);
    }

    private void execute(GenJob job) {
        try {
            executor.execute(() -> run(job));
        } catch (RejectedExecutionException e) {
            // only while the pool shuts down; the step stays queued, and the stop runs it (see sweepStuck)
            String what = null;
            synchronized (this) {
                if (!refusalLogged) what = job.describe(clock.getAsLong());
                refusalLogged = true;
            }
            if (what != null) MiddleEarth.LOGGER.logWarn("The world generation pool refused " + what + "; refused steps stay queued until the stop runs them");
        }
    }

    private void run(GenJob job) {
        long start = System.nanoTime();
        if (!job.start(clock.getAsLong())) return;
        CompletableFuture<?> pending;
        GenJob outer = STATS ? WORK_HERE.get() : null;
        if (STATS) WORK_HERE.set(job);
        try {
            pending = job.work.get();
        } catch (Throwable t) {
            job.settle();
            finish(job, start);
            job.result.completeExceptionally(t);
            return;
        } finally {
            job.leftThread();
            if (STATS) restoreWorkHere(outer);
        }
        pending.whenComplete((value, failure) -> {
            job.settle();
            finish(job, start);
            if (failure != null) job.result.completeExceptionally(failure);
            else job.result.complete(value);
        });
    }

    private void finish(GenJob job, long start) {
        long took = System.nanoTime() - start;
        synchronized (this) {
            for (int dx = -job.radius; dx <= job.radius; dx++)
                for (int dz = -job.radius; dz <= job.radius; dz++)
                    claimed.remove(ChunkPos.toLong(job.x + dx, job.z + dz));
            if (job.released) overdue--;
            else freeLane(job);
            active.remove(job);
            lastFinishNanos = System.nanoTime();
            doneByKind[job.kind]++;
            costNanos[job.kind] += (took - costNanos[job.kind]) / 16;
        }
        dispatch();
    }

    private static void restoreWorkHere(GenJob outer) {
        if (outer == null) WORK_HERE.remove();
        else WORK_HERE.set(outer);
    }

    // under the lock: "depth@lanes" for each lane count that saw a nested step
    private String describeNesting() {
        StringBuilder out = new StringBuilder();
        for (int l = 0; l < deepestAtLanes.length; l++)
            if (deepestAtLanes[l] > 0) out.append(out.isEmpty() ? "" : " ").append(deepestAtLanes[l]).append('@').append(l);
        return out.isEmpty() ? "none" : out.toString();
    }

    // under the lock
    private void freeLane(GenJob job) {
        running--;
        runningByKind[job.kind]--;
        if (job.cls >= 0) CLASS_RUNNING.decrementAndGet(job.cls);
    }

    /**
     * Main thread. A step queued past the age limit lost its execution (the pool never ran it) and is executed once
     * more; while the server stops, a step queued past the shorter stop limit runs on a thread of its own, since nothing
     * else will run it (never on the server thread: a step may wait on another generation thread, see StandingWater). Only
     * a queued step is run again: its single start means nothing has written its chunks yet, and only that one run
     * ever will. A step running past the limit may still be writing, so it is never completed or failed: it gives back
     * its lane but keeps its claims, and only while fewer such steps run than lanes are open, so slow steps can't hold
     * every lane, yet the memory brake still bounds the work at twice the lanes.
     */
    public void sweepStuck(boolean stopping) {
        long now = clock.getAsLong();
        List<GenJob> again = null, here = null;
        List<String> lines = null;
        GenJob held = null;
        boolean released = false;
        synchronized (this) {
            if (active.isEmpty()) return;
            int open = openLanes();
            for (GenJob job : active) {
                long age = now - job.dispatchedNanos;
                int state = job.state();
                if (state == GenJob.QUEUED && stopping && age > STOP_STUCK_NANOS && !job.ranOnStop) {
                    job.ranOnStop = true;
                    if (here == null) here = new ArrayList<>();
                    here.add(job);
                    lines = line(lines, "World generation step " + job.describe(now) + " was never started; running it on a thread of its own");
                } else if (state == GenJob.QUEUED && age > STUCK_NANOS && !job.retried) {
                    job.retried = true;
                    if (again == null) again = new ArrayList<>();
                    again.add(job);
                    lines = line(lines, "World generation step " + job.describe(now) + " was never started; executing it again");
                } else if (state == GenJob.RUNNING && age > STUCK_NANOS && !job.released) {
                    if (overdue >= open) {
                        if (held == null) held = job;
                        continue;
                    }
                    job.released = true;
                    overdue++;
                    freeLane(job);
                    released = true;
                    lines = line(lines, "World generation step " + job.describe(now) + " is still running; its lane is released, its chunks stay claimed ("
                            + overdue + " released and still running)");
                }
            }
            if (held != null && (!stuckReported || now - nextStuckReport >= 0)) {
                stuckReported = true;
                nextStuckReport = now + STUCK_REPORT_NANOS;
                lines = line(lines, "World generation step " + held.describe(now) + " is still running, with as many released steps running as lanes are open; it keeps its lane");
            }
        }
        if (lines != null) for (String line : lines) MiddleEarth.LOGGER.logWarn(line);
        if (again != null) for (GenJob job : again) execute(job);
        if (here != null) for (GenJob job : here) runAlone(job);
        if (released) dispatch();
    }

    // a stop-time run: a named daemon thread, so the server thread's stop loop keeps going (and logging) whatever the step waits on
    private void runAlone(GenJob job) {
        Thread thread = new Thread(() -> run(job), "ME stop generation step");
        thread.setDaemon(true);
        thread.setUncaughtExceptionHandler((t, e) -> MiddleEarth.LOGGER.logError("A stop-time generation step failed: " + e));
        thread.start();
    }

    private static List<String> line(List<String> lines, String line) {
        List<String> out = lines != null ? lines : new ArrayList<>();
        out.add(line);
        return out;
    }

    /** Released steps still running. */
    public synchronized int overdue() {
        return overdue;
    }

    /** Steps holding a lane. */
    public synchronized int running() {
        return running;
    }

    /** A test's clock in place of System.nanoTime, for an instance the test made; the worlds' own never get one. */
    public void clockForTests(LongSupplier testClock) {
        clock = testClock;
    }

    // under the lock: the oldest dispatched steps, oldest first
    private void describeOldest(StringBuilder out, long now) {
        if (active.isEmpty()) return;
        List<GenJob> oldest = new ArrayList<>(active);
        oldest.sort(Comparator.comparingLong(job -> job.dispatchedNanos));
        out.append(", steps [");
        for (int i = 0; i < Math.min(DESCRIBED_JOBS, oldest.size()); i++) out.append(i == 0 ? "" : "; ").append(oldest.get(i).describe(now));
        out.append(oldest.size() > DESCRIBED_JOBS ? "; ...]" : "]");
    }

    /** Main thread, once per world tick. */
    public void tick(ServerWorld world, int savesNow, int limit) {
        // vanilla's stop ticks the chunk manager on every pass; then only stuck steps are seen to, nothing else of ours runs
        if (ServerStop.stopping(world.getServer())) {
            sweepStuck(true);
            return;
        }
        if (++ticks % 10 != 0) return;
        sweepStuck(false);
        List<ServerPlayerEntity> list = world.getPlayers();
        long[] snapshot = new long[list.size()];
        for (int i = 0; i < snapshot.length; i++) snapshot[i] = list.get(i).getChunkPos().toLong();
        players = snapshot;

        viewDistance = world.getServer().getPlayerManager().getViewDistance();
        int waitingNow;
        int[] byClass = new int[3];
        int counted = 0;
        synchronized (this) {
            waitingNow = waiting.size();
            // demand by distance class for the core budget; past 4096 jobs the rest are taken to split the same way
            for (GenJob job : waiting) {
                if (counted++ >= 4096) break;
                byClass[classOf(job)]++;
            }
        }
        if (waitingNow > 4096) for (int c = 0; c < 3; c++) byClass[c] = (int) ((long) byClass[c] * waitingNow / 4096);
        waitingByClass = byClass;
        double tickMs = world.getServer().getAverageNanosPerTick() / 1_000_000.0;
        // with the timer, lanes follow it instead
        if (!WIDE) retune(tickMs);
        int l = lanes;

        boolean calm = !late && !savesBehind && oldGenAfterGc() < 0.60 && waitingNow < l * 8 && !SaveLanes.unloadQueueHeld();
        if (LOOKAHEAD_ON) lookahead(world, list, calm);
        dispatch();

        if (STATS && ticks % 200 == 0) {
            StringBuilder kinds = new StringBuilder();
            String nesting;
            synchronized (this) {
                nesting = describeNesting();
                for (int k = 0; k < costNanos.length; k++)
                    if (doneByKind[k] > 0) kinds.append(" s").append(k).append('=').append(doneByKind[k]).append('/')
                            .append(costNanos[k] / 1000).append("us");
                java.util.Arrays.fill(doneByKind, 0);
            }
            MiddleEarth.LOGGER.logInfoMsg("[genStats] lanes " + l + " (wide " + wideLanes + ", peak " + peakLanes + "), running " + running + ", overdue " + overdue
                    + ", waiting " + waitingNow + ", tick " + Math.round(tickMs) + " ms (own " + Math.round(ChunkWait.effectiveTickMs())
                    + "), saves " + savesNow + ", old gen " + Math.round(oldGenAfterGc() * 100) + "%, gc " + Math.round(gcShare * 100)
                    + "%, late " + late + ", " + SaveLanes.describe() + ", lookahead " + lookaheadTickets + ", " + UnloadPacing.describeQueue(world)
                    + ", done/cost" + kinds + ", deepest nested step (depth@lanes) " + nesting);
            lookaheadTickets = 0;
        }
    }

    private static synchronized void startTimer() {
        if (timer != null) return;
        timer = java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "ME gen lanes");
            t.setDaemon(true);
            return t;
        });
        timer.scheduleAtFixedRate(GenTraffic::retuneAll, RETUNE_MS, RETUNE_MS, java.util.concurrent.TimeUnit.MILLISECONDS);
    }

    private static synchronized void stopTimer() {
        if (timer == null) return;
        timer.shutdownNow();
        timer = null;
    }

    private static void retuneAll() {
        try {
            double tickMs = ChunkWait.effectiveTickMs();
            GenTraffic[] all;
            synchronized (ALL) {
                all = ALL.toArray(new GenTraffic[0]);
            }
            if (WIDE) for (GenTraffic g : all) g.retune(tickMs);
            SaveLanes.step();
        } catch (Throwable t) {
            MiddleEarth.LOGGER.logError("World generation lane timer: " + t);
        }
    }

    // the lane targets from the server's state; publishes them, and the next dispatch or finish follows them
    private void retune(double tickMs) {
        int saves = savesInFlight.getAsInt();
        late = tickMs > LATE_TICK_MS;
        savesBehind = saves > saveLimit * 3 / 4 || PrecompressedChunks.overBudget();
        double old = oldGenAfterGc();
        memoryTight = old > 0.75;
        heldChunksTight = old > HELD_CHUNKS_OLD_GEN;
        // the collector brake is part of the new controller: off with it, as before
        gcShare = WIDE ? gcShare() : 0;
        int waitingNow;
        synchronized (this) {
            waitingNow = waiting.size();
        }
        long t = laneTargets(lanes, permits, late, savesBehind, old, gcShare, SaveLanes.brakePersists(), waitingNow, MIN_LANES, MAX_LANES);
        lanes = (int) (t >>> 32);
        wideLanes = (int) t;
        // a parked server thread doesn't tick, so newly opened lanes are filled from here
        if (WIDE) dispatch();
    }

    /**
     * The lane math, kept apart so tests can drive it: the normal width in the high 32 bits, the width while parked in
     * a chunk wait in the low. Under the core budget the lanes are its permits (late ticks and the save backlog are its
     * inputs); otherwise they tune themselves from those signals. A nearly full heap halves them either way, and a busy
     * garbage collector holds them (over 15% of wall time) or closes two (over 30%). Parked, every lane opens unless
     * memory, saves, the collector or a lasting compress brake (see SaveLanes) say no.
     */
    public static long laneTargets(int lanes, int[] permits, boolean late, boolean savesBehind, double oldGen, double gc,
                                   boolean saveBrake, int waiting, int minLanes, int maxLanes) {
        int l = lanes;
        if (permits != null) l = Math.max(1, permits[NEAR] + permits[AHEAD] + permits[FAR]);
        if (oldGen > 0.90) l = Math.max(1, l / 2);
        else if (permits == null && (late || savesBehind || gc > 0.30)) l = Math.max(minLanes, l - 2);
        else if (permits == null && gc <= 0.15 && waiting > l) l = Math.min(maxLanes, l + 1);
        boolean brake = oldGen > 0.75 || savesBehind || gc > 0.15 || saveBrake;
        int wide = brake ? l : maxLanes;
        return ((long) l << 32) | (wide & 0xFFFFFFFFL);
    }

    // the share of wall time spent in garbage collection since the last call; allocates nothing
    private double gcShare() {
        gcWindow.sample();
        return gcWindow.gcShare();
    }

    private void lookahead(ServerWorld world, List<ServerPlayerEntity> list, boolean calm) {
        int reach = world.getServer().getPlayerManager().getViewDistance() + 2;
        Map<UUID, double[]> seen = new HashMap<>();
        for (ServerPlayerEntity player : list) {
            ChunkPos pos = player.getChunkPos();
            double[] m = motion.get(player.getUuid());
            if (m == null) m = new double[]{pos.x, pos.z, 0, 0};
            m[2] += ((pos.x - m[0]) - m[2]) / 4;
            m[3] += ((pos.z - m[1]) - m[3]) / 4;
            m[0] = pos.x;
            m[1] = pos.z;
            seen.put(player.getUuid(), m);
            double speed = Math.sqrt(m[2] * m[2] + m[3] * m[3]);
            if (!calm || speed < 0.08) continue;
            int tx = pos.x + (int) Math.round(m[2] / speed * reach);
            int tz = pos.z + (int) Math.round(m[3] / speed * reach);
            world.getChunkManager().addTicket(LOOKAHEAD, new ChunkPos(tx, tz), 0);
            lookaheadTickets++;
            ServerCounters.lookahead(ChunkPos.toLong(tx, tz));
        }
        motion.keySet().retainAll(seen.keySet());
        motion.putAll(seen);
    }

    private long nearestPlayer(int x, int z) {
        long best = 64;
        for (long p : players) best = Math.min(best, Math.max(Math.abs(ChunkPos.getPackedX(p) - x), Math.abs(ChunkPos.getPackedZ(p) - z)));
        return best;
    }

    /** The old generation's share of the heap after its last collection. */
    public static double oldGenShare() {
        return oldGenAfterGc();
    }

    /** Whether -Dmiddleearth.genStats=true asked for the stats lines. */
    public static boolean statsOn() {
        return STATS;
    }

    private static double oldGenAfterGc() {
        Runtime rt = Runtime.getRuntime();
        MemoryUsage usage = OLD_GEN != null ? OLD_GEN.getCollectionUsage() : null;
        if (usage != null) return (double) usage.getUsed() / (usage.getMax() > 0 ? usage.getMax() : rt.maxMemory());
        // no old pool: every heap pool's size after its last collection, against the whole heap
        long afterGc = 0;
        boolean any = false;
        for (MemoryPoolMXBean pool : ManagementFactory.getMemoryPoolMXBeans()) {
            if (pool.getType() != MemoryType.HEAP) continue;
            MemoryUsage u = pool.getCollectionUsage();
            if (u == null) continue;
            afterGc += u.getUsed();
            any = true;
        }
        if (any && afterGc > 0) return (double) afterGc / rt.maxMemory();
        return (double) (rt.totalMemory() - rt.freeMemory()) / rt.maxMemory();
    }

    private boolean tryClaim(GenJob job) {
        for (int dx = -job.radius; dx <= job.radius; dx++)
            for (int dz = -job.radius; dz <= job.radius; dz++)
                if (claimed.contains(ChunkPos.toLong(job.x + dx, job.z + dz))) return false;
        for (int dx = -job.radius; dx <= job.radius; dx++)
            for (int dz = -job.radius; dz <= job.radius; dz++)
                claimed.add(ChunkPos.toLong(job.x + dx, job.z + dz));
        return true;
    }

    private static boolean overlapsAny(GenJob job, List<GenJob> others) {
        for (GenJob other : others) {
            int reach = job.radius + other.radius;
            if (Math.abs(job.x - other.x) <= reach && Math.abs(job.z - other.z) <= reach) return true;
        }
        return false;
    }
}

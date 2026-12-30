package net.sevenstars.middleearth.perf;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.sevenstars.middleearth.mixin.perf.ServerChunkLoadingManagerAccessor;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Paces the queued chunk unloads, each of which saves its chunk. Vanilla runs queued unloads within the tick's time
 * budget, and beyond a backlog of 2000 it runs the excess at once whatever the time; with the lookahead unloading tens
 * of thousands of chunks, that excess alone started thousands of saves in one tick, past the in-flight cap. Here, while
 * the disk is behind, no unload runs: each would be one more unwritten save. A held unload keeps its chunk in memory,
 * so past a ceiling the oldest go on in small slices, at most SLICE a tick and only while fewer than the cap plus a
 * slice are in flight. The slices only keep the oldest moving: the lookahead queues unloads faster than they run, so
 * while any queue is over its ceiling the lookahead schedules no new generation (see SaveLanes.unloadQueueHeld). The
 * backlog, and so the ceiling, drops to a quarter once old gen passes 60% after a collection (GenTraffic.heldChunksTight),
 * below the save lanes' 70% full-heap level, as each held unload keeps its chunk on the heap.
 * The queue is only ever taken from its head, so unloads run in the order vanilla queued them.
 * One per chunk-loading manager, server thread only.
 * Off with unloadPacing=false in the perf settings: unloads then run as vanilla runs them. A flush save is never paced:
 * save-all flush writes every queued unload, each save waiting for room on the disk (see ServerChunkLoadingManagerMixin).
 */
public final class UnloadPacing {
    public static final boolean ENABLED = PerfSettings.flag("unloadPacing", true);

    /** Whether this server's unloads are paced: never during a flush save or once it is stopping, when the drain is vanilla's. */
    public static boolean paces(MinecraftServer server, boolean flushing) {
        return ENABLED && !flushing && !ServerStop.stopping(server);
    }
    /** Vanilla's backlog, beyond which it runs queued unloads past the tick's time budget. */
    public static final int VANILLA_BACKLOG = 2000;
    // each queued unload holds a whole chunk, so with old gen filling the backlog is held lower
    private static final int TIGHT_BACKLOG = 500;
    private static final int CEILING_FACTOR = 4;
    /** The most unloads a tick runs past a held disk, once the queue is over the ceiling. */
    public static final int SLICE = 64;
    // never reset: the stats line logs the change since its last line
    private static final AtomicLong FORCED = new AtomicLong();
    private static final AtomicLong LOGGED = new AtomicLong();
    // generation stays held this long after the last drain any manager began over its ceiling (drains run every tick)
    private static final long OVER_HOLD_NANOS = 1_000_000_000L;
    private static volatile long lastOverNanos = System.nanoTime() - 2 * OVER_HOLD_NANOS;

    private final int savesCap;
    private boolean held;
    private int sliceLeft;

    public UnloadPacing(int savesCap) {
        this.savesCap = savesCap;
    }

    public static int backlog(boolean heldChunksTight) {
        return heldChunksTight ? TIGHT_BACKLOG : VANILLA_BACKLOG;
    }

    /** The queue length past which a held disk still lets the oldest unloads through, a slice a tick. */
    public static int ceiling(int backlog) {
        return backlog * CEILING_FACTOR;
    }

    /** A drain starts: how many unloads run regardless of the time budget (vanilla's max(0, queued - 2000)). */
    public int startDrain(int queued, int backlog, boolean diskBehind) {
        if (queued > ceiling(backlog)) lastOverNanos = System.nanoTime();
        held = diskBehind;
        if (!held) return Math.max(0, queued - backlog);
        sliceLeft = slice(queued, backlog);
        return sliceLeft;
    }

    /** Before each unload of the drain: whether it may run. The disk is checked every time, so a drain stops as it falls behind. */
    public boolean mayRun(int queued, int backlog, boolean diskBehind, int inFlight) {
        if (!held) {
            if (!diskBehind) return true;
            held = true;
            sliceLeft = slice(queued, backlog);
        }
        if (sliceLeft <= 0 || inFlight >= savesCap + SLICE) return false;
        sliceLeft--;
        FORCED.incrementAndGet();
        return true;
    }

    /** Whether any manager began a drain over its ceiling within the last second. */
    public static boolean queueOver() {
        return System.nanoTime() - lastOverNanos < OVER_HOLD_NANOS;
    }

    private static int slice(int queued, int backlog) {
        return Math.clamp((long) queued - ceiling(backlog), 0, SLICE);
    }

    /** The unloads queued in this world's chunk manager and the chunks waiting on them, for the stats lines. */
    public static String describeQueue(ServerWorld world) {
        if (!(world.getChunkManager().chunkLoadingManager instanceof ServerChunkLoadingManagerAccessor manager)) return "unload queue n/a";
        return "unload queue " + manager.middleearth$getUnloadTaskQueue().size() + " (chunks waiting " + manager.middleearth$getChunksToUnload().size() + ")";
    }

    /** Unloads run past a held disk since the server started. */
    public static long forcedSoFar() {
        return FORCED.get();
    }

    /** Unloads run past a held disk since the last stats line. */
    public static String describeAndReset() {
        long total = FORCED.get();
        return "unload drain forced " + (total - LOGGED.getAndSet(total));
    }
}

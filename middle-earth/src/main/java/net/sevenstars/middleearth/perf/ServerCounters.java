package net.sevenstars.middleearth.perf;

import it.unimi.dsi.fastutil.longs.Long2LongLinkedOpenHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.chunk.ChunkStatus;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.perf.playersave.PlayerSaves;

import java.util.List;

/**
 * Always-on server counters, sampled once a second and logged every 10 s with -Dmiddleearth.genStats=true:
 * main-thread chunk hand-offs (count and drain time per tick), ticket updates per tick, the status chunks had when they
 * unloaded, how many lookahead tickets led to a FULL chunk within 60 s, points-of-interest sections in memory, save
 * bytes in flight, old-gen growth per minute, each world's unload queue, GCLocker collections per minute and unloads run
 * past a held disk. Every count is written by the server thread only; the cost is two clock reads per hand-off and per ticket update.
 * The per-system split of the tick comes from profiles instead (a counter per system would cost more than it shows).
 */
public final class ServerCounters {
    private static final int SAMPLE_TICKS = 20;
    private static final int LOG_SAMPLES = 10;
    private static final long LOOKAHEAD_WINDOW_TICKS = 1200;
    private static final int LOOKAHEAD_TRACKED = 65536;
    private static final List<ChunkStatus> STATUSES = ChunkStatus.createOrderedList();

    // server thread only
    private static long handoffs, handoffNanos, ticketUpdates, ticketNanos;
    private static int handoffDepth;
    private static final long[] unloadedByStatus = new long[STATUSES.size() + 1];
    private static final Long2LongLinkedOpenHashMap lookaheadSince = new Long2LongLinkedOpenHashMap();
    private static long lookaheadHits, lookaheadMisses, serverTicks;
    private static String last = "";

    // the window being logged
    private static long winHandoffs, winHandoffNanos, winTickets, winTicketNanos, maxHandoffNanosPerSecond;
    private static int samples;
    private static double oldGenAtStart = -1;
    private static long lockersAtStart;

    private ServerCounters() {
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(ServerCounters::tick);
        ServerChunkEvents.CHUNK_LOAD.register((world, chunk) -> reachedFull(chunk.getPos().toLong()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> reset());
    }

    /** A main-thread chunk task starts; returns the clock for handoffEnd. */
    public static long handoffStart() {
        handoffDepth++;
        return System.nanoTime();
    }

    /** A main-thread chunk task ended; a task run inside another adds no time of its own. */
    public static void handoffEnd(long start) {
        handoffs++;
        if (--handoffDepth == 0) handoffNanos += System.nanoTime() - start;
    }

    /** One ticket-level update pass ran for nanos; changed is whether it moved any chunk's level. */
    public static void ticketUpdate(long nanos, boolean changed) {
        if (changed) ticketUpdates++;
        ticketNanos += nanos;
    }

    /** Main-thread chunk tasks since the last sample; with no ticks running, as in a stop, it only grows. */
    public static long handoffCount() {
        return handoffs;
    }

    /** Ticket-level passes that moved a level since the last sample; with no ticks running it only grows. */
    public static long ticketChangeCount() {
        return ticketUpdates;
    }

    /** A chunk holder is unloading with this status (null: nothing generated yet). */
    public static void unloaded(ChunkStatus status) {
        unloadedByStatus[status == null ? 0 : status.getIndex() + 1]++;
    }

    /** A lookahead ticket went on this chunk. */
    public static void lookahead(long chunk) {
        if (lookaheadSince.size() >= LOOKAHEAD_TRACKED) return;
        lookaheadSince.putIfAbsent(chunk, serverTicks);
    }

    private static void reachedFull(long chunk) {
        if (lookaheadSince.containsKey(chunk)) {
            lookaheadSince.remove(chunk);
            lookaheadHits++;
        }
    }

    /** Lookahead tickets of the last 60 s whose chunk hasn't reached FULL yet. */
    public static int lookaheadPending() {
        return lookaheadSince.size();
    }

    /** The last logged line, for diagnostics. */
    public static String describe() {
        return last;
    }

    private static void tick(MinecraftServer server) {
        serverTicks++;
        while (!lookaheadSince.isEmpty() && serverTicks - lookaheadSince.get(lookaheadSince.firstLongKey()) > LOOKAHEAD_WINDOW_TICKS) {
            lookaheadSince.removeFirstLong();
            lookaheadMisses++;
        }
        if (serverTicks % SAMPLE_TICKS != 0) return;
        sample();
        if (++samples >= LOG_SAMPLES) log(server);
    }

    private static void sample() {
        if (oldGenAtStart < 0) {
            oldGenAtStart = GenTraffic.oldGenShare();
            lockersAtStart = GcWatch.lockerCollections();
        }
        maxHandoffNanosPerSecond = Math.max(maxHandoffNanosPerSecond, handoffNanos);
        winHandoffs += handoffs;
        winHandoffNanos += handoffNanos;
        winTickets += ticketUpdates;
        winTicketNanos += ticketNanos;
        handoffs = handoffNanos = ticketUpdates = ticketNanos = 0;
    }

    private static void log(MinecraftServer server) {
        long ticks = (long) samples * SAMPLE_TICKS;
        double minutes = ticks / 1200.0;
        double oldGenSlope = (GenTraffic.oldGenShare() - oldGenAtStart) / minutes;
        double lockersPerMinute = (GcWatch.lockerCollections() - lockersAtStart) / minutes;
        last = "hand-offs " + round((double) winHandoffs / ticks) + "/tick (" + round(winHandoffNanos / 1e6 / ticks) + " ms, worst second "
                + round(maxHandoffNanosPerSecond / 1e6) + " ms), ticket updates " + round((double) winTickets / ticks) + "/tick ("
                + round(winTicketNanos / 1e6 / ticks) + " ms), poi sections " + poiSections(server) + ", save bytes "
                + (PrecompressedChunks.pendingBytes() >> 20) + " MB, old gen " + Math.round(oldGenSlope * 100) + "%/min, " + unloadQueues(server) + ", gclocker "
                + round(lockersPerMinute) + "/min, lookahead full " + lookaheadHits + "/" + (lookaheadHits + lookaheadMisses)
                + ", unloaded " + unloadedStatuses() + ", " + LightStats.describeAndReset(ticks / 20.0) + ", " + HolderMapView.describeAndReset() + ", " + AutosavePacing.describeAndReset()
                + ", " + UnloadPacing.describeAndReset() + (PlayerSaves.ON ? ", " + PlayerSaves.describeAndReset() : "")
                + SaveStageTimers.describeAndReset();
        if (GenTraffic.statsOn()) MiddleEarth.LOGGER.logInfoMsg("[serverStats] " + last);
        winHandoffs = winHandoffNanos = winTickets = winTicketNanos = maxHandoffNanosPerSecond = 0;
        samples = 0;
        oldGenAtStart = -1;
        lookaheadHits = lookaheadMisses = 0;
        java.util.Arrays.fill(unloadedByStatus, 0);
    }

    // the overworld's queue, where the players are; other worlds only when they have one
    private static String unloadQueues(MinecraftServer server) {
        StringBuilder out = new StringBuilder();
        for (ServerWorld world : server.getWorlds()) {
            String queue = UnloadPacing.describeQueue(world);
            if (out.isEmpty() || !queue.startsWith("unload queue 0 ")) {
                if (!out.isEmpty()) out.append(", ");
                out.append(world.getRegistryKey().getValue().getPath()).append(' ').append(queue);
            }
        }
        return out.toString();
    }

    private static long poiSections(MinecraftServer server) {
        long sum = 0;
        for (ServerWorld world : server.getWorlds())
            if (world.getChunkManager().chunkLoadingManager instanceof PoiRetentionHolder holder) sum += holder.middleearth$poiSections();
        return sum;
    }

    private static String unloadedStatuses() {
        StringBuilder out = new StringBuilder();
        if (unloadedByStatus[0] > 0) out.append("none=").append(unloadedByStatus[0]).append(' ');
        for (int i = 0; i < STATUSES.size(); i++)
            if (unloadedByStatus[i + 1] > 0) out.append(STATUSES.get(i).getId()).append('=').append(unloadedByStatus[i + 1]).append(' ');
        return out.toString().trim();
    }

    private static double round(double v) {
        return Math.round(v * 100) / 100.0;
    }

    private static void reset() {
        handoffs = handoffNanos = ticketUpdates = ticketNanos = 0;
        handoffDepth = 0;
        winHandoffs = winHandoffNanos = winTickets = winTicketNanos = maxHandoffNanosPerSecond = 0;
        samples = 0;
        oldGenAtStart = -1;
        lookaheadSince.clear();
        lookaheadHits = lookaheadMisses = serverTicks = 0;
        java.util.Arrays.fill(unloadedByStatus, 0);
        last = "";
    }
}

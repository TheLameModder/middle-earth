package net.sevenstars.middleearth.perf;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

/**
 * When the server thread is parked waiting for chunks (a blocking getChunk: /forceload add, pre-generation tools,
 * a teleport into new land) no gameplay runs, so world generation may use every lane it is allowed. The time spent
 * parked is also taken out of the tick time the generation controls read, so a blocked batch doesn't read as lag
 * afterwards. Real lag (a tick slow for any other reason) still counts in full.
 */
public final class ChunkWait {
    private ChunkWait() {
    }

    private static final int WINDOW = 100;

    // written on the server thread only; parkedSince is read by the lane timer and the core budget
    private static int depth;
    private static volatile long parkedSince;
    private static long tickStart, waitedThisTick;
    private static final long[] ticks = new long[WINDOW];
    private static int tickIndex, tickCount;
    private static long tickSum;
    private static volatile double effectiveTickMs = -1;

    public static void register() {
        ServerTickEvents.START_SERVER_TICK.register(server -> {
            // a tick never starts inside a chunk wait; clears a wait an exception cut short
            depth = 0;
            parkedSince = 0;
            tickStart = System.nanoTime();
            waitedThisTick = 0;
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (tickStart == 0) return;
            long took = Math.max(0, System.nanoTime() - tickStart - waitedThisTick);
            tickSum += took - ticks[tickIndex];
            ticks[tickIndex] = took;
            tickIndex = (tickIndex + 1) % WINDOW;
            if (tickCount < WINDOW) tickCount++;
            effectiveTickMs = tickSum / (double) tickCount / 1_000_000.0;
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> reset());
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            // the marker is optional (another mod may rewrite the wait); without it waits simply count as ticks
            if (PerfSettings.genWaitWide() && !markerApplied()) net.sevenstars.middleearth.MiddleEarth.LOGGER.logWarn(
                    "Chunk-wait marker not applied: world generation won't widen while the server waits for chunks");
        });
    }

    // the executor's handler methods are named after ChunkWaitMixin's, so finding one shows the mixin was woven
    private static boolean markerApplied() {
        for (Class<?> inner : net.minecraft.server.world.ServerChunkManager.class.getDeclaredClasses()) {
            if (!net.minecraft.util.thread.ThreadExecutor.class.isAssignableFrom(inner)) continue;
            for (java.lang.reflect.Method m : inner.getDeclaredMethods()) if (m.getName().contains("middleearth$parked")) return true;
        }
        return false;
    }

    private static void reset() {
        depth = 0;
        parkedSince = 0;
        tickStart = 0;
        waitedThisTick = 0;
        java.util.Arrays.fill(ticks, 0);
        tickIndex = 0;
        tickCount = 0;
        tickSum = 0;
        effectiveTickMs = -1;
    }

    /** Server thread, as a blocking chunk wait starts. */
    public static void enter() {
        if (depth++ == 0) parkedSince = System.nanoTime();
    }

    /** Server thread, as it ends. */
    public static void exit() {
        if (depth <= 0) return;
        if (--depth == 0) {
            waitedThisTick += System.nanoTime() - parkedSince;
            parkedSince = 0;
        }
    }

    /** True once the server thread has been parked in a chunk wait for at least minMillis. Any thread. */
    public static boolean parkedFor(long minMillis) {
        long since = parkedSince;
        return since != 0 && System.nanoTime() - since >= minMillis * 1_000_000L;
    }

    /** Mean tick time over the last 100 ticks without time parked in chunk waits; -1 before the first tick. */
    public static double effectiveTickMs() {
        return effectiveTickMs;
    }
}

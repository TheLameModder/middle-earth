package net.sevenstars.middleearth.perf;

import net.sevenstars.middleearth.MiddleEarth;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Bounds each pass of the stopping server's task loop. Vanilla's stop alternates two loops: an outer one that asks
 * whether every world has finished saving and ticks each chunk manager (which saves and unloads), and an inner one that
 * runs queued tasks until the tick deadline. If the inner loop keeps finding a reason to go on, the outer one never
 * runs again and the stop hangs without a word. While the server stops, each inner pass gets at most BOUND_NANOS and
 * then returns to the outer loop, which carries on saving as before: nothing is skipped, and the stop still waits for
 * every world. The first bounded return, then at most one every 30 s, logs why the loop ran on (see StopDiagnostics).
 * Server thread only; the counts are reset when a stop begins.
 */
public final class ShutdownTaskBound {
    public static final long BOUND_NANOS = 5_000_000_000L;
    private static final long LOG_EVERY_NANOS = 30_000_000_000L;

    private static int returns, logs;
    private static long nextLog;

    private ShutdownTaskBound() {
    }

    /** The inner loop's stop test: done's answer, or true once boundNanos have passed since this call. */
    public static BooleanSupplier bounded(BooleanSupplier done, long boundNanos, Supplier<String> why) {
        long start = System.nanoTime();
        return () -> {
            if (done.getAsBoolean()) return true;
            long now = System.nanoTime();
            if (now - start < boundNanos) return false;
            returned(now, now - start, why);
            return true;
        };
    }

    private static void returned(long now, long ran, Supplier<String> why) {
        returns++;
        if (logs > 0 && now - nextLog < 0) return;
        logs++;
        nextLog = now + LOG_EVERY_NANOS;
        MiddleEarth.LOGGER.logWarn("The stopping server's task loop ran " + ran / 1_000_000L + " ms without reaching its end; back to the save loop ("
                + returns + " bounded so far): " + why.get());
    }

    /** Bounded returns since the stop began. */
    public static int returns() {
        return returns;
    }

    /** Lines logged since the stop began. */
    public static int logs() {
        return logs;
    }

    static void reset() {
        returns = 0;
        logs = 0;
        nextLog = 0;
    }
}

package net.sevenstars.middleearth.perf;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Paces the timed autosave. Vanilla's autosave (and a plain save-all) saves every dirty loaded chunk at once: each one
 * is copied on the server thread and held until the disk writes it, which with 100 players is some 20,000 copies in
 * one tick, enough to fill the heap. Vanilla also saves dirty chunks a few at a time every tick, but only those queued
 * for it, and a freshly generated chunk never is. So while the server runs and the disk is behind, the autosave queues
 * each chunk it skips for that saver instead. Chunks still generating are skipped by vanilla's autosave anyway and are
 * written on unload or at stop, as before. Saves on stop and save-all flush still write everything at once.
 */
public final class AutosavePacing {
    /** Off with autosavePacing=false in the perf settings: the autosave then saves every chunk at once, as vanilla does. */
    public static final boolean ENABLED = PerfSettings.flag("autosavePacing", true);
    private static final AtomicLong LEFT = new AtomicLong();
    // for gametests only: makes the disk count as behind for the autosave and unload pacing; a hold a failed test left
    // set lapses on its own
    private static final long HOLD_LIMIT_NANOS = 120_000_000_000L;
    private static volatile boolean forcedBehind;
    private static volatile long forcedAt;

    private AutosavePacing() {
    }

    /** Whether an autosave should leave this chunk to the per-tick saver. */
    public static boolean leaveToTickSaver(boolean serverRunning, boolean diskBehind) {
        return leaveToTickSaver(ENABLED, serverRunning, diskBehind);
    }

    public static boolean leaveToTickSaver(boolean pacingOn, boolean serverRunning, boolean diskBehind) {
        return pacingOn && serverRunning && diskBehind;
    }

    /** While set, and for at most two minutes, the autosave and unload pacing treat the disk as behind. */
    public static void forceDiskBehind(boolean forced) {
        forcedAt = System.nanoTime();
        forcedBehind = forced;
    }

    public static boolean forcedBehind() {
        return forcedBehind && System.nanoTime() - forcedAt < HOLD_LIMIT_NANOS;
    }

    /** Chunks left to the per-tick saver since the last stats line, without resetting the count. */
    public static long leftSoFar() {
        return LEFT.get();
    }

    public static void left() {
        LEFT.incrementAndGet();
    }

    public static String describeAndReset() {
        return "autosave left to the tick saver " + LEFT.getAndSet(0);
    }
}

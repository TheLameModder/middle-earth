package net.sevenstars.middleearth.perf;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.sevenstars.middleearth.perf.cpu.CoreBudget;

/**
 * The world-generation traffic controller's compress lanes: how many chunk saver threads may encode and compress at
 * once. They narrow when the garbage collector keeps being held up by JNI critical regions, or is busy while old gen
 * still has room (with old gen full, fewer lanes would only hold more unsaved chunks in memory), and
 * widen again while saves queue and the collector is calm. Generation lanes are held by a separate signal, the same
 * collector signs whatever old gen holds, once they persist: a full heap keeps saves wide and generation held. The
 * limit applied is the smaller of this width and the core budget's save permits. Generation is also held at once,
 * with no wait for the collector signs, while a chunk unload queue is over its ceiling (see UnloadPacing): the
 * lookahead stops adding chunks that would only queue to unload. Saves while the server stops are
 * never held back. The limit is a permit gate on the saver threads only, so the server thread never waits on it.
 */
public final class SaveLanes {
    public static final int SAVER_THREADS = Math.max(2, Math.min(16, Runtime.getRuntime().availableProcessors() / 2));
    private static final double GC_BRAKE = 0.15;
    // above this old-gen share a busy collector is a full heap, which narrower saves would only make fuller
    private static final double FULL_HEAP_OLD_GEN = 0.70;
    // GCLocker-initiated collections in one half-second window that count as a burst
    private static final long LOCKER_BURST = 2;
    // windows in a row under the brake before generation lanes are held too (3 s)
    private static final int PERSIST_WINDOWS = 6;

    private static final GcWatch.Window WINDOW = new GcWatch.Window();
    private static int width = SAVER_THREADS, budget = Integer.MAX_VALUE, brakeWindows;
    private static volatile boolean stopping, persists, unloadHeld;
    private static long unloadHeldWindows;
    private static volatile String last = "compress " + SAVER_THREADS + "/" + SAVER_THREADS;

    private SaveLanes() {
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> reset(false));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> reset(true));
    }

    private static synchronized void reset(boolean stop) {
        stopping = stop;
        width = SAVER_THREADS;
        brakeWindows = 0;
        persists = false;
        unloadHeld = false;
        unloadHeldWindows = 0;
        apply();
    }

    /** The core budget's save permits, or Integer.MAX_VALUE while it doesn't control saves. */
    public static synchronized void budget(int permits) {
        budget = permits;
        apply();
    }

    /** One controller window, from the lane timer; nothing while the server stops, so no hold comes back. */
    public static synchronized void step() {
        if (stopping || ServerStop.forced()) return;
        WINDOW.sample();
        boolean brake = brake(WINDOW.gcShare(), WINDOW.lockerCollections(), GenTraffic.oldGenShare());
        boolean hold = genHold(WINDOW.gcShare(), WINDOW.lockerCollections());
        brakeWindows = hold ? brakeWindows + 1 : 0;
        unloadHeld = UnloadPacing.queueOver();
        if (unloadHeld) unloadHeldWindows++;
        persists = brakeWindows >= PERSIST_WINDOWS || unloadHeld;
        width = compressTarget(width, SAVER_THREADS, brake, CoreBudget.SAVES.waiting() > 0);
        last = "compress " + width + "/" + SAVER_THREADS + (brake ? " (braked: gc " + Math.round(WINDOW.gcShare() * 100)
                + "%, locker " + WINDOW.lockerCollections() + ")" : "") + (persists ? ", generation held" : "")
                + (unloadHeld ? " (unload queue)" : "") + ", unload-queue holds " + unloadHeldWindows + " windows";
        apply();
    }

    /** True while an unload queue over its ceiling holds generation: the lookahead then schedules nothing new. */
    public static boolean unloadQueueHeld() {
        return unloadHeld;
    }

    /** True once the generation hold has lasted a few seconds: generation lanes then hold back. */
    public static boolean brakePersists() {
        return persists;
    }

    public static String describe() {
        return last;
    }

    /** Whether one window's collector signals call for fewer compress lanes. */
    public static boolean brake(double gcShare, long lockerCollections, double oldGenShare) {
        return lockerCollections >= LOCKER_BURST || gcShare > GC_BRAKE && oldGenShare < FULL_HEAP_OLD_GEN;
    }

    /** Whether one window's collector signals call for holding generation back: as the brake, but at any old gen. */
    public static boolean genHold(double gcShare, long lockerCollections) {
        return lockerCollections >= LOCKER_BURST || gcShare > GC_BRAKE;
    }

    /**
     * The next compress width: one fewer under the brake (never below one), one more while saves queue and the
     * collector is calm, otherwise unchanged.
     */
    public static int compressTarget(int width, int max, boolean brake, boolean savesQueued) {
        if (brake) return Math.max(1, width - 1);
        if (savesQueued) return Math.min(max, width + 1);
        return Math.min(max, Math.max(1, width));
    }

    private static void apply() {
        CoreBudget.SAVES.limit(stopping ? Integer.MAX_VALUE : Math.min(budget, width));
    }
}

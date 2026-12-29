package net.sevenstars.middleearth.perf;

import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.chunk.light.LevelPropagator;
import net.sevenstars.middleearth.MiddleEarth;

import java.lang.ref.WeakReference;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;

/**
 * Once a stop passes 60 s, logs every 60 s where the server thread is and the state of each world's player-distance
 * trackers (distances held, updates pending). A tracker whose figures change between reports is still being fed; fixed
 * figures with the thread in the same place mean a loop that no longer converges. Read-only: it takes no locks, reads
 * the trackers' sizes without synchronising (a stale figure is fine for this), and stops nothing. A daemon thread,
 * ended when the server has stopped.
 */
public final class ShutdownWatchdog {
    private static final long FIRST_REPORT_SECONDS = 60, REPORT_EVERY_SECONDS = 60;
    private static final int STACK_FRAMES = 30;
    // every player-distance tracker made (see DistanceFromNearestPlayerTrackerMixin); weak, so a closed world's go
    private static final Queue<WeakReference<LevelPropagator>> TRACKERS = new ConcurrentLinkedQueue<>();
    private static volatile Thread watcher;

    private ShutdownWatchdog() {
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STOPPING.register(ShutdownWatchdog::start);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> end());
    }

    /** A new player-distance tracker, from its constructor. */
    public static void tracked(LevelPropagator tracker) {
        TRACKERS.removeIf(ref -> ref.get() == null);
        TRACKERS.add(new WeakReference<>(tracker));
    }

    private static void start(MinecraftServer server) {
        end();
        Thread serverThread = server.getThread();
        Thread thread = new Thread(() -> watch(serverThread), "ME Shutdown Watchdog");
        thread.setDaemon(true);
        thread.setUncaughtExceptionHandler((t, e) -> MiddleEarth.LOGGER.logError("The shutdown watchdog stopped: " + e));
        watcher = thread;
        thread.start();
    }

    private static void end() {
        Thread thread = watcher;
        watcher = null;
        if (thread != null) thread.interrupt();
    }

    private static void watch(Thread serverThread) {
        long start = System.nanoTime();
        try {
            TimeUnit.SECONDS.sleep(FIRST_REPORT_SECONDS);
            while (watcher == Thread.currentThread()) {
                report(serverThread, TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - start));
                TimeUnit.SECONDS.sleep(REPORT_EVERY_SECONDS);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void report(Thread serverThread, long seconds) {
        StringBuilder out = new StringBuilder("The server has been stopping for ").append(seconds).append(" s; player-distance trackers:");
        try {
            for (WeakReference<LevelPropagator> ref : TRACKERS) {
                LevelPropagator tracker = ref.get();
                if (tracker == null) continue;
                Long2ByteMap distances = ((ChunkDistanceLimit.Distances) tracker).middleearth$distances();
                out.append(tracker instanceof ChunkDistanceLimit ? " [view" : " [spawning").append(": ").append(distances.size())
                        .append(" held, ").append(tracker.getPendingUpdateCount()).append(" pending]");
            }
            out.append("; server thread ").append(serverThread.getState()).append(" at:");
            StackTraceElement[] stack = serverThread.getStackTrace();
            for (int i = 0; i < Math.min(STACK_FRAMES, stack.length); i++) out.append("\n\tat ").append(stack[i]);
        } catch (RuntimeException e) {
            out.append(" (could not read: ").append(e).append(')');
        }
        MiddleEarth.LOGGER.logWarn(out.toString());
    }
}

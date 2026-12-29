package net.sevenstars.middleearth.perf.playersave;

import net.minecraft.server.MinecraftServer;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.perf.PerfSettings;

import java.nio.file.Path;

/**
 * Player saves off the server thread. Vanilla writes three files for every player on every save (player data, stats,
 * advancements), all on the server thread, so a 100-player autosave tick blocks on 300 writes. Here the server thread
 * runs vanilla's save methods in full, other mods' hooks on them included, and only the disk writes they end in go
 * to one worker, holding the NBT and JSON vanilla built (PlayerSaveQueue, PlayerFileWrites).
 *  - Writes are queued only on a running server's own thread; anything else, and every save during a stop, runs as
 *    vanilla's.
 *  - Every read of those files (login, the stats and advancement loads, an advancement reload) first waits for that
 *    file's pending write, so a quick rejoin loads the newest save.
 *  - /save-all flush waits for every queued write. A stop first drains the queue and retries what failed.
 * One queue per running server, made when it starts and drained and cleared at its stop (also when a JVM shutdown
 * hook stops it, since that waits for the server thread to finish). Writes queued when the process ends without a
 * stop are lost, as unsaved play is in vanilla. Another mod that reads a player's file straight after vanilla's save,
 * in the same tick and not through vanilla's load, sees the previous file until the worker has written it. Off with
 * playerSavesOffThread=false in the perf settings, which leaves vanilla's code untouched.
 */
public final class PlayerSaves {
    public static final boolean ON = PerfSettings.flag("perf", true) && PerfSettings.flag("playerSavesOffThread", true);
    private static final String THREAD_NAME = "ME Player Saver";

    private static final Object LOCK = new Object();
    private static PlayerSaveQueue queue;
    private static MinecraftServer owner;
    private static final long[] TOTALS = new long[3];

    private PlayerSaves() {
    }

    private static final long[] BODIES = new long[3];

    /** Whether a write on this thread goes to the queue: the running server's own thread, outside its stop. */
    public static boolean queueing() {
        MinecraftServer server;
        synchronized (LOCK) {
            server = owner;
        }
        return server != null && server.isRunning() && server.isOnThread();
    }

    /** From the start of the server's run, before anything loads or saves a player. */
    public static void start(MinecraftServer server) {
        PlayerSaveQueue old;
        synchronized (LOCK) {
            if (owner == server) return;
            old = queue;
            queue = new PlayerSaveQueue(THREAD_NAME);
            owner = server;
        }
        // a server that ended without reaching its stop
        if (old != null) old.drainForStop();
    }

    /** Queues a write; only where queueing() holds, so the queue is there. Runs it here if the server has just stopped. */
    public static void submit(PlayerFileWrite write) {
        PlayerSaveQueue q;
        synchronized (LOCK) {
            q = queue;
        }
        if (q != null) q.submit(write);
        else if (!write.write()) MiddleEarth.LOGGER.logWarn("[player saves] " + write.target() + " was written as the server stopped and failed");
    }

    /** Vanilla's save method for player data (0), stats (1) or advancements (2) ran to its end; counted for the tests. */
    public static void bodyRan(int kind) {
        synchronized (LOCK) {
            BODIES[kind]++;
        }
    }

    public static long bodiesRan(int kind) {
        synchronized (LOCK) {
            return BODIES[kind];
        }
    }

    /** Waits until the file has no pending write. Any thread. */
    public static void awaitWritten(Path file) {
        PlayerSaveQueue q;
        synchronized (LOCK) {
            q = queue;
        }
        if (q != null) q.awaitWritten(file);
    }

    public static void flush(MinecraftServer server) {
        PlayerSaveQueue q = queueOf(server);
        if (q != null) q.flush();
    }

    /** From the start of the server's stop, before its own last saves. */
    public static void stop(MinecraftServer server) {
        PlayerSaveQueue q = queueOf(server);
        if (q == null) return;
        q.drainForStop();
        synchronized (LOCK) {
            if (queue == q) {
                addCounts(q);
                queue = null;
                owner = null;
            }
        }
    }

    /** For the stats line: files written, writes replaced while waiting, and failures since the last call. */
    public static String describeAndReset() {
        synchronized (LOCK) {
            if (queue != null) addCounts(queue);
            String out = "player files written " + TOTALS[0] + " (replaced while waiting " + TOTALS[1] + ", failed " + TOTALS[2] + ")";
            TOTALS[0] = TOTALS[1] = TOTALS[2] = 0;
            return out;
        }
    }

    // under LOCK
    private static void addCounts(PlayerSaveQueue q) {
        long[] counts = q.takeCounts();
        for (int i = 0; i < TOTALS.length; i++) TOTALS[i] += counts[i];
    }

    private static PlayerSaveQueue queueOf(MinecraftServer server) {
        synchronized (LOCK) {
            return owner == server ? queue : null;
        }
    }
}

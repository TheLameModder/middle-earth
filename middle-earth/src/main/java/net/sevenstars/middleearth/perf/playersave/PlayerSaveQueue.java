package net.sevenstars.middleearth.perf.playersave;

import net.sevenstars.middleearth.MiddleEarth;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Player file writes on one worker thread. Each file has at most one waiting write, and a newer one replaces it; a
 * file being written is never written again until that write ends, so an older snapshot can never land after a newer
 * one. awaitWritten lets a reader wait for a file: it waits out a running write and writes a waiting one itself.
 * After drainForStop every write runs on the caller, as vanilla's. All state is guarded by one lock.
 */
public final class PlayerSaveQueue {
    private static final long STOP_REPORT_EVERY_MS = 30_000;
    private static final int STOP_RETRIES = 3;
    private static final long STOP_RETRY_PAUSE_MS = 100;

    private final Object lock = new Object();
    private final LinkedHashMap<Path, PlayerFileWrite> queued = new LinkedHashMap<>();
    private final Set<Path> writing = new HashSet<>();
    // failed writes no newer write has replaced; retried at stop
    private final LinkedHashMap<Path, PlayerFileWrite> failed = new LinkedHashMap<>();
    private final Thread worker;
    private boolean stopping;
    private long written, replaced, failures;

    public PlayerSaveQueue(String threadName) {
        worker = new Thread(this::run, threadName);
        worker.setDaemon(true);
        worker.setUncaughtExceptionHandler((thread, e) -> MiddleEarth.LOGGER.logError("[player saves] " + thread.getName() + " stopped", e instanceof Exception ex ? ex : new RuntimeException(e)));
        worker.start();
    }

    private static Path key(Path path) {
        return path.toAbsolutePath().normalize();
    }

    /** Queues a write, replacing any write of the same file still waiting. After drainForStop it runs here. */
    public void submit(PlayerFileWrite write) {
        Path key = key(write.target());
        synchronized (lock) {
            if (!stopping) {
                if (queued.put(key, write) != null) replaced++;
                failed.remove(key);
                lock.notifyAll();
                return;
            }
        }
        writeHere(key, write);
    }

    /** Returns once the file has no write waiting or running; a waiting one is written on this thread. */
    public void awaitWritten(Path path) {
        Path key = key(path);
        PlayerFileWrite mine;
        boolean interrupted = false;
        synchronized (lock) {
            while (writing.contains(key)) interrupted |= waitOnce();
            mine = queued.remove(key);
            if (mine != null) writing.add(key);
        }
        if (mine != null) finish(key, mine, attempt(mine));
        if (interrupted) Thread.currentThread().interrupt();
    }

    /** Returns once every write queued so far has ended. */
    public void flush() {
        boolean interrupted = false;
        synchronized (lock) {
            while (!queued.isEmpty() || !writing.isEmpty()) interrupted |= waitOnce();
        }
        if (interrupted) Thread.currentThread().interrupt();
    }

    /** Writes everything still queued, retries what failed, and from then on writes on the caller. */
    public void drainForStop() {
        synchronized (lock) {
            stopping = true;
            lock.notifyAll();
        }
        joinWorker();
        retryFailed();
    }

    /** Written, replaced-while-waiting and failed counts since the last call. */
    public long[] takeCounts() {
        synchronized (lock) {
            long[] counts = {written, replaced, failures};
            written = replaced = failures = 0;
            return counts;
        }
    }

    private void run() {
        while (true) {
            Map.Entry<Path, PlayerFileWrite> next;
            synchronized (lock) {
                while ((next = takeReady()) == null) {
                    if (stopping && queued.isEmpty()) return;
                    // nothing interrupts the worker on purpose, and its writes must finish
                    waitOnce();
                }
            }
            finish(next.getKey(), next.getValue(), attempt(next.getValue()));
        }
    }

    // the first waiting write whose file isn't being written, marked as being written; under the lock
    private Map.Entry<Path, PlayerFileWrite> takeReady() {
        for (Iterator<Map.Entry<Path, PlayerFileWrite>> it = queued.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Path, PlayerFileWrite> e = it.next();
            if (writing.contains(e.getKey())) continue;
            it.remove();
            writing.add(e.getKey());
            return Map.entry(e.getKey(), e.getValue());
        }
        return null;
    }

    private void writeHere(Path key, PlayerFileWrite write) {
        boolean interrupted = false;
        synchronized (lock) {
            while (writing.contains(key)) interrupted |= waitOnce();
            // anything still waiting for this file is older than this write
            queued.remove(key);
            writing.add(key);
        }
        finish(key, write, attempt(write));
        if (interrupted) Thread.currentThread().interrupt();
    }

    private static boolean attempt(PlayerFileWrite write) {
        try {
            return write.write();
        } catch (RuntimeException e) {
            MiddleEarth.LOGGER.logError("[player saves] writing " + write.target() + " failed", e);
            return false;
        }
    }

    private void finish(Path key, PlayerFileWrite write, boolean ok) {
        synchronized (lock) {
            writing.remove(key);
            if (ok) {
                written++;
            } else {
                failures++;
                if (!queued.containsKey(key)) failed.put(key, write);
            }
            lock.notifyAll();
        }
    }

    private void joinWorker() {
        boolean interrupted = false;
        while (worker.isAlive()) {
            try {
                worker.join(STOP_REPORT_EVERY_MS);
            } catch (InterruptedException e) {
                interrupted = true;
            }
            if (worker.isAlive()) {
                synchronized (lock) {
                    MiddleEarth.LOGGER.logWarn("[player saves] stopping still waits on " + (queued.size() + writing.size()) + " player files");
                }
            }
        }
        if (interrupted) Thread.currentThread().interrupt();
    }

    private void retryFailed() {
        for (int round = 0; round < STOP_RETRIES; round++) {
            List<Map.Entry<Path, PlayerFileWrite>> left;
            synchronized (lock) {
                if (failed.isEmpty()) return;
                left = new ArrayList<>(failed.entrySet());
                failed.clear();
            }
            pause();
            for (Map.Entry<Path, PlayerFileWrite> e : left) writeHere(e.getKey(), e.getValue());
        }
        synchronized (lock) {
            if (!failed.isEmpty())
                MiddleEarth.LOGGER.logError("[player saves] still not saved after " + STOP_RETRIES + " tries at stop: " + failed.keySet());
        }
    }

    private static void pause() {
        try {
            Thread.sleep(STOP_RETRY_PAUSE_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // one wait under the lock; true if it was interrupted, which the caller passes on once its wait is over
    private boolean waitOnce() {
        try {
            lock.wait();
            return false;
        } catch (InterruptedException e) {
            return true;
        }
    }
}

package net.sevenstars.middleearth.perf;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * One generation step held by GenTraffic. Its state only moves forward: queued (dispatched, a lane counted, not yet
 * started), running (its work began, and its step future hasn't settled; a writer may be live, possibly on a pool
 * thread the step handed off to), settled. A queued job starts at most once, whichever of its executions reaches it
 * first. The fields without their own guard are read and written under the owning GenTraffic's lock.
 */
final class GenJob {
    static final int QUEUED = 0, RUNNING = 1, SETTLED = 2;

    final int kind, x, z, radius;
    final long key, seq;
    // how many steps up the chain of steps whose work submitted this one (genStats only, else 0)
    final int depth;
    final Supplier<? extends CompletableFuture<?>> work;
    final CompletableFuture<Object> result;

    int cls = -1;
    long dispatchedNanos;
    // its lane was given back while it still ran; its claims stay until it settles
    boolean released;
    // executed again after it sat queued past the age limit
    boolean retried;
    // the stop ran it on a thread of its own
    boolean ranOnStop;

    private final AtomicInteger state = new AtomicInteger(QUEUED);
    private volatile Thread thread;
    private volatile long startedNanos;

    GenJob(int kind, int x, int z, int radius, long key, long seq, int depth, Supplier<? extends CompletableFuture<?>> work,
           CompletableFuture<Object> result) {
        this.depth = depth;
        this.kind = kind;
        this.x = x;
        this.z = z;
        this.radius = radius;
        this.key = key;
        this.seq = seq;
        this.work = work;
        this.result = result;
    }

    /** Whether this execution is the one that runs it; any other finds it taken and does nothing. */
    boolean start(long now) {
        if (!state.compareAndSet(QUEUED, RUNNING)) return false;
        startedNanos = now;
        thread = Thread.currentThread();
        return true;
    }

    /** The synchronous part of its work has returned. */
    void leftThread() {
        thread = null;
    }

    void settle() {
        state.set(SETTLED);
    }

    int state() {
        return state.get();
    }

    /** Kind, chunk, state, seconds since dispatch, and the thread it is on, if any. */
    String describe(long now) {
        Thread t = thread;
        int s = state.get();
        return "s" + kind + " at " + x + "," + z + " " + (s == QUEUED ? "queued" : s == RUNNING ? "running" : "settled")
                + " " + (now - dispatchedNanos) / 1_000_000_000L + " s" + (released ? " (lane released)" : "")
                + (t != null ? " on " + t.getName() : s == RUNNING && startedNanos != 0 ? " (handed off)" : "");
    }
}

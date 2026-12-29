package net.sevenstars.middleearth.perf;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;

import java.util.Arrays;
import java.util.concurrent.locks.StampedLock;

/**
 * The chunk manager's visible holder map, kept up to date in place instead of copied. Vanilla publishes a fresh copy of
 * its live holder map (85k entries on a busy server, three arrays of 2 MB or more) on every tick the holders changed,
 * so other threads can read it without a lock. Here the live map's puts and removes since the last publish are
 * replayed onto the visible map at the same point in the tick, in the same order, so it holds the same entries in the
 * same link order as a copy would.
 * <p>
 * Only the server thread changes the visible map, under the write lock, and only for the replay; it reads it without
 * a lock. Other threads (the lighting thread looking holders up) take the read lock around each read, never an
 * optimistic one, as a probe of a map being changed can loop or throw before it could be validated. A tick with more
 * changes than half the map, or more than the pending buffer holds, publishes a fresh copy as vanilla does; the old map
 * is then never changed again, so a reader still holding it is safe.
 * <p>
 * The server thread can reach the publish point while it is itself walking the visible map (a chunk loaded mid-loop
 * runs the chunk manager's update). Its walks are bracketed with beginIteration and endIteration, and a publish while
 * one is open copies instead, leaving the walked map as the snapshot vanilla's copy would have been.
 */
public final class HolderMapView<V> {
    /** The chunk manager holding a view, so walks outside it (the chunk stats) can bracket themselves too. */
    public interface Owner {
        HolderMapView<?> middleearth$holderView();
    }

    // past this many changes since the last publish, a fresh copy is cheaper than replaying them
    private static final int MAX_PENDING = 16_384;
    private static final int START_CAPACITY = 256;

    private static long replays, fallbacks, forcedByIteration, maxPending;

    private final StampedLock lock = new StampedLock();
    private long[] keys = new long[START_CAPACITY];
    private Object[] values = new Object[START_CAPACITY];
    private int count;
    private boolean overflowed;
    private int iterating; // server-thread walks of the visible map open now

    /** The live map took holder at key (server thread). */
    public void recordPut(long key, V holder) {
        record(key, holder);
    }

    /** The live map dropped key (server thread). */
    public void recordRemove(long key) {
        record(key, null);
    }

    private void record(long key, Object holderOrNull) {
        if (overflowed) return;
        if (count == keys.length) {
            if (count >= MAX_PENDING) {
                overflowed = true;
                clearPending();
                return;
            }
            keys = Arrays.copyOf(keys, count * 2);
            values = Arrays.copyOf(values, count * 2);
        }
        keys[count] = key;
        values[count++] = holderOrNull;
    }

    /**
     * Replays the changes since the last publish onto visible, under the write lock, and reports true; or reports false
     * when a fresh copy of live should be published instead (the pending changes are then dropped, as the copy holds
     * them). Server thread, at vanilla's publish point.
     */
    public boolean replay(Long2ObjectLinkedOpenHashMap<V> visible, Long2ObjectLinkedOpenHashMap<V> live) {
        maxPending = Math.max(maxPending, count);
        if (iterating > 0) forcedByIteration++;
        if (visible == null || overflowed || iterating > 0 || count > live.size() / 2) {
            fallbacks++;
            clearPending();
            overflowed = false;
            return false;
        }
        long stamp = lock.writeLock();
        try {
            applyPending(visible);
        } finally {
            lock.unlockWrite(stamp);
        }
        replays++;
        clearPending();
        return true;
    }

    @SuppressWarnings("unchecked")
    private void applyPending(Long2ObjectLinkedOpenHashMap<V> visible) {
        for (int i = 0; i < count; i++) {
            Object holder = values[i];
            if (holder == null) visible.remove(keys[i]);
            else visible.put(keys[i], (V) holder);
        }
    }

    private void clearPending() {
        Arrays.fill(values, 0, count, null);
        count = 0;
    }

    /** A server-thread walk of the visible map starts; pair with endIteration in a finally. */
    public void beginIteration() {
        iterating++;
    }

    public void endIteration() {
        iterating--;
    }

    /** A lookup from a thread other than the server thread: under the read lock. */
    public V readGet(Long2ObjectLinkedOpenHashMap<V> visible, long key) {
        long stamp = lock.readLock();
        try {
            return visible.get(key);
        } finally {
            lock.unlockRead(stamp);
        }
    }

    /** Taken around a whole off-thread walk of the visible map (crash reports, dumps); pass the stamp to endRead. */
    public long beginRead() {
        return lock.readLock();
    }

    public void endRead(long stamp) {
        lock.unlockRead(stamp);
    }

    /** Taken around the swap to a fresh copy; pass the stamp to endWrite. */
    public long beginWrite() {
        return lock.writeLock();
    }

    public void endWrite(long stamp) {
        lock.unlockWrite(stamp);
    }

    /** Publishes since the last call: replayed, fresh copies, and the most changes one publish carried. */
    public static String describeAndReset() {
        String line = "holder map replays " + replays + ", copies " + fallbacks + " (" + forcedByIteration + " forced by an open walk), most changes "
                + maxPending;
        replays = fallbacks = forcedByIteration = maxPending = 0;
        return line;
    }
}

package net.sevenstars.middleearth.perf;

import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;

/**
 * Iterators reused instead of made per loop, for vanilla loops that walk a small list once per block of a volume (the
 * geode's distribution points and cracks, for every block of its box). They are handed out only inside an open scope
 * (one feature call). An iterator is busy from the moment it is taken until it runs out or its scope closes, and a busy
 * one is never handed out again, so nested loops and a re-entrant call each get their own. The elements are copied
 * when the iterator is taken (no allocation once the buffer has grown), so a walk is the list's own order; the loops
 * these serve never change their list while walking it. Past POOL busy iterators, or outside a scope, the list's own
 * iterator is used.
 */
public final class ReusedIterators {
    private static final int POOL = 16;
    private static final int START_CAPACITY = 16;
    private static final ThreadLocal<Pool> POOLS = ThreadLocal.withInitial(Pool::new);

    private ReusedIterators() {
    }

    /** Opens a scope on this thread; pass the result to close, in a finally. */
    public static int open() {
        return ++POOLS.get().depth;
    }

    /** Closes the scope: every iterator taken in it is free again. */
    public static void close(int scope) {
        Pool pool = POOLS.get();
        for (Snapshot<?> s : pool.snapshots) if (s.scope >= scope) s.scope = 0;
        pool.depth = scope - 1;
    }

    public static <T> Iterator<T> over(List<T> list) {
        Pool pool = POOLS.get();
        if (pool.depth == 0) return list.iterator();
        for (Snapshot<?> free : pool.snapshots) {
            if (free.scope == 0) {
                @SuppressWarnings("unchecked") Snapshot<T> snapshot = (Snapshot<T>) free;
                snapshot.fill(list, pool.depth);
                return snapshot;
            }
        }
        return list.iterator();
    }

    private static final class Pool {
        final Snapshot<?>[] snapshots = new Snapshot<?>[POOL];
        int depth;

        Pool() {
            for (int i = 0; i < POOL; i++) snapshots[i] = new Snapshot<>();
        }
    }

    private static final class Snapshot<T> implements Iterator<T> {
        private Object[] items = new Object[START_CAPACITY];
        private int size;
        private int cursor;
        int scope; // 0 while free, else the scope it was taken in

        void fill(List<T> list, int scope) {
            int n = list.size();
            if (items.length < n) items = new Object[Math.max(n, items.length * 2)];
            list.toArray(items);
            if (items.length > n) items[n] = null;
            size = n;
            cursor = 0;
            this.scope = scope;
        }

        @Override
        public boolean hasNext() {
            if (cursor < size) return true;
            scope = 0; // ran out: free for the next loop
            return false;
        }

        @Override
        @SuppressWarnings("unchecked")
        public T next() {
            if (cursor >= size) throw new NoSuchElementException();
            return (T) items[cursor++];
        }
    }
}

package net.sevenstars.middleearth.test;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.test.TestContext;
import net.sevenstars.middleearth.perf.HolderMapView;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The in-place holder map against vanilla's copy. After random churn (new keys, replaced holders, removals, and a key
 * put, removed and put again in one tick) the visible map must hold what a fresh copy of the live map holds, in the
 * same link order. While the server thread churns, threads reading through the lock must never fail, hang, or miss
 * a key that stays in the map. And a publish reached in the middle of a server-thread walk must leave the walked map
 * exactly as it was, as vanilla's copy did, while the published map still matches the live one.
 */
public class HolderMapTests {
    private static final int KEY_POOL = 50_000;
    private static final int ROUNDS = 200;
    private static final int OVERFLOW_ROUND = 120;
    private static final int OVERFLOW_OPS = 20_000; // more than the pending buffer holds
    private static final int ANCHORS = 1_000;
    private static final int CHURN_TICKS = 10_000;
    private static final int CHURN_OPS = 48;
    private static final int READERS = 2;
    private static final long READER_JOIN_MILLIS = 10_000;
    private static final int WALK_KEYS = 5_000;
    private static final int MID_WALK_OPS = 600;

    @GameTest(maxTicks = 400)
    public void holderMapMatchesClone(TestContext context) {
        Random random = new Random(20261228L);
        Long2ObjectLinkedOpenHashMap<Object> live = new Long2ObjectLinkedOpenHashMap<>();
        Long2ObjectLinkedOpenHashMap<Object> visible = live.clone();
        HolderMapView<Object> view = new HolderMapView<>();
        int replays = 0, copies = 0;
        for (int round = 0; round < ROUNDS; round++) {
            int ops = round == OVERFLOW_ROUND ? OVERFLOW_OPS : 1 + random.nextInt(round < 20 ? 4_000 : 1_500);
            for (int i = 0; i < ops; i++) churn(random, live, view);
            if (view.replay(visible, live)) replays++;
            else {
                visible = live.clone();
                copies++;
            }
            context.assertTrue(sameInOrder(live, visible), "round " + round + ": the visible map differs from a copy of the live one");
        }
        context.assertTrue(replays > ROUNDS / 2, "too few replays to test them: " + replays);
        context.assertTrue(copies > 0, "the copy fallback never ran");
        context.complete();
    }

    @GameTest(maxTicks = 2_000)
    public void lockedReadsSurviveChurn(TestContext context) throws InterruptedException {
        Random random = new Random(20261229L);
        Long2ObjectLinkedOpenHashMap<Object> live = new Long2ObjectLinkedOpenHashMap<>();
        Object[] anchors = new Object[ANCHORS];
        for (int k = 0; k < ANCHORS; k++) live.put(k, anchors[k] = new Object());
        HolderMapView<Object> view = new HolderMapView<>();
        AtomicReference<Long2ObjectLinkedOpenHashMap<Object>> published = new AtomicReference<>(live.clone());
        AtomicBoolean stop = new AtomicBoolean();
        AtomicReference<String> failure = new AtomicReference<>();
        List<Thread> readers = new ArrayList<>();
        for (int r = 0; r < READERS; r++) {
            Thread reader = new Thread(() -> read(view, published, anchors, stop, failure), "holder-map-test-reader-" + r);
            reader.setDaemon(true);
            reader.start();
            readers.add(reader);
        }
        try {
            for (int tick = 0; tick < CHURN_TICKS && failure.get() == null; tick++) {
                int ops = tick % 2_500 == 0 ? OVERFLOW_OPS : CHURN_OPS;
                for (int i = 0; i < ops; i++) churnAbove(random, live, view);
                Long2ObjectLinkedOpenHashMap<Object> visible = published.get();
                if (!view.replay(visible, live)) {
                    Long2ObjectLinkedOpenHashMap<Object> fresh = live.clone();
                    long stamp = view.beginWrite();
                    try {
                        published.set(fresh);
                    } finally {
                        view.endWrite(stamp);
                    }
                }
            }
        } finally {
            stop.set(true);
        }
        for (Thread reader : readers) {
            reader.join(READER_JOIN_MILLIS);
            context.assertTrue(!reader.isAlive(), reader.getName() + " hung");
        }
        context.assertTrue(failure.get() == null, String.valueOf(failure.get()));
        context.assertTrue(sameInOrder(live, published.get()), "the visible map differs from the live one after the churn");
        context.complete();
    }

    @GameTest
    public void openWalkKeepsItsSnapshot(TestContext context) {
        Random random = new Random(20261230L);
        Long2ObjectLinkedOpenHashMap<Object> live = new Long2ObjectLinkedOpenHashMap<>();
        for (int k = 0; k < WALK_KEYS; k++) live.put(k, new Object());
        HolderMapView<Object> view = new HolderMapView<>();
        Long2ObjectLinkedOpenHashMap<Object> visible = live.clone();
        List<Object> before = new ArrayList<>(visible.values());
        List<Object> walked = new ArrayList<>();
        view.beginIteration();
        try {
            Iterator<Object> walk = visible.values().iterator();
            for (int i = 0; walk.hasNext(); i++) {
                walked.add(walk.next());
                if (i != WALK_KEYS / 3) continue;
                // the walk loads a chunk, and the chunk manager's update publishes mid-loop
                for (int op = 0; op < MID_WALK_OPS; op++) churn(random, live, view);
                context.assertTrue(!view.replay(visible, live), "a publish during an open walk replayed onto the walked map");
                Long2ObjectLinkedOpenHashMap<Object> fresh = live.clone();
                context.assertTrue(sameInOrder(live, fresh), "the copy published mid-walk differs from the live map");
            }
        } finally {
            view.endIteration();
        }
        context.assertTrue(sameValues(before, walked), "the walk did not see exactly the map as it was when the walk began");
        context.assertTrue(sameValues(before, new ArrayList<>(visible.values())), "the walked map was changed");
        // with the walk closed, publishes replay in place again
        Long2ObjectLinkedOpenHashMap<Object> next = live.clone();
        for (int op = 0; op < MID_WALK_OPS; op++) churn(random, live, view);
        context.assertTrue(view.replay(next, live), "a publish after the walk closed still copied");
        context.assertTrue(sameInOrder(live, next), "the replay after the walk differs from the live map");
        context.complete();
    }

    private static boolean sameValues(List<Object> a, List<Object> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (a.get(i) != b.get(i)) return false;
        return true;
    }

    private static void read(HolderMapView<Object> view, AtomicReference<Long2ObjectLinkedOpenHashMap<Object>> published, Object[] anchors,
                             AtomicBoolean stop, AtomicReference<String> failure) {
        Random random = new Random(Thread.currentThread().getName().hashCode());
        try {
            while (!stop.get()) {
                Long2ObjectLinkedOpenHashMap<Object> visible = published.get();
                int anchor = random.nextInt(ANCHORS);
                if (view.readGet(visible, anchor) != anchors[anchor]) {
                    failure.compareAndSet(null, "anchor " + anchor + " read wrong while the map changed");
                    return;
                }
                view.readGet(visible, ANCHORS + random.nextInt(KEY_POOL));
            }
        } catch (RuntimeException e) {
            failure.compareAndSet(null, "a locked read threw " + e);
        }
    }

    // one change to the live map, recorded as the mixin records it
    private static void churn(Random random, Long2ObjectLinkedOpenHashMap<Object> live, HolderMapView<Object> view) {
        long key = random.nextInt(KEY_POOL);
        switch (random.nextInt(4)) {
            case 0, 1 -> put(live, view, key, new Object());
            case 2 -> remove(live, view, key);
            default -> {
                // put, removed and put again within the tick: it must end at the end of the link order, as in the live map
                put(live, view, key, new Object());
                remove(live, view, key);
                put(live, view, key, new Object());
            }
        }
    }

    // churn that leaves the anchor keys alone
    private static void churnAbove(Random random, Long2ObjectLinkedOpenHashMap<Object> live, HolderMapView<Object> view) {
        long key = ANCHORS + random.nextInt(KEY_POOL);
        if (random.nextBoolean()) put(live, view, key, new Object());
        else remove(live, view, key);
    }

    private static void put(Long2ObjectLinkedOpenHashMap<Object> live, HolderMapView<Object> view, long key, Object holder) {
        view.recordPut(key, holder);
        live.put(key, holder);
    }

    private static void remove(Long2ObjectLinkedOpenHashMap<Object> live, HolderMapView<Object> view, long key) {
        view.recordRemove(key);
        live.remove(key);
    }

    private static boolean sameInOrder(Long2ObjectLinkedOpenHashMap<Object> live, Long2ObjectLinkedOpenHashMap<Object> visible) {
        Long2ObjectLinkedOpenHashMap<Object> copy = live.clone();
        if (copy.size() != visible.size()) return false;
        LongArrayList copyKeys = new LongArrayList(copy.keySet()), visibleKeys = new LongArrayList(visible.keySet());
        if (!copyKeys.equals(visibleKeys)) return false;
        List<Object> copyValues = new ArrayList<>(copy.values()), visibleValues = new ArrayList<>(visible.values());
        for (int i = 0; i < copyValues.size(); i++) if (copyValues.get(i) != visibleValues.get(i)) return false;
        return true;
    }
}

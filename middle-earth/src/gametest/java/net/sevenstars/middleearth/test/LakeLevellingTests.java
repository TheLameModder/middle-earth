package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.sevenstars.middleearth.features.generation.chunkgen.map.MiddleEarthHeightMap;
import net.sevenstars.middleearth.features.generation.chunkgen.map.StandingWater;
import net.sevenstars.middleearth.features.generation.chunkgen.map.WaterTestHooks;
import net.sevenstars.middleearth.features.generation.dimension.DimensionRegistryME;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReferenceArray;

/**
 * Lake levelling under threads and in any order. Each test starts from forgotten levels: several threads levelling the
 * same lake at once must agree with one thread alone and record the lake once; three first-touch orders must give the
 * same cell levels and the same outlet water at every column; and a body whose levelling fails must hand the failure to
 * a thread waiting on it, then level cleanly on the next call.
 */
public class LakeLevellingTests {
    // name, centre x, centre z (blocks), half-width
    private static final int[][] LAKES = {{128960, 49344, 1100}, {97620, 72900, 400}};
    private static final int MIRRORMERE = 1;
    private static final int THREADS = 8;
    private static final int STRIDE = 2;
    private static final long SHUFFLE_SEED = 7L;
    private static final long WAIT_SECONDS = 10;

    private static void prepare(TestContext ctx) {
        ServerWorld me = ctx.getWorld().getServer().getWorld(DimensionRegistryME.ME_WORLD_KEY);
        if (me != null) me.getChunk(0, 0);
        else MiddleEarthHeightMap.setSeed(0L);
    }

    // the cells of a lake's window, as {ci, ck}, east to west then north to south
    private static List<int[]> cells(int[] lake) {
        int size = WaterTestHooks.cellSize();
        int lo = Math.floorDiv(lake[0] - lake[2], size), hi = Math.floorDiv(lake[0] + lake[2], size);
        int top = Math.floorDiv(lake[1] - lake[2], size), bottom = Math.floorDiv(lake[1] + lake[2], size);
        List<int[]> out = new ArrayList<>();
        for (int ck = top; ck <= bottom; ck++)
            for (int ci = hi; ci >= lo; ci--) out.add(new int[]{ci, ck});
        return out;
    }

    private static int[] levels(List<int[]> cells) {
        int[] out = new int[cells.size()];
        for (int j = 0; j < out.length; j++) out[j] = WaterTestHooks.levelOf(cells.get(j)[0], cells.get(j)[1]);
        return out;
    }

    // body records by place and biome; a body levelled twice shows up as a repeat
    private static int repeats() {
        Set<String> seen = new HashSet<>();
        int repeats = 0;
        for (StandingWater.Body b : StandingWater.bodies()) if (!seen.add(b.biome() + " " + b.x() + " " + b.z())) repeats++;
        return repeats;
    }

    @GameTest(maxTicks = 2400)
    public void threadsAgreeOnALake(TestContext ctx) throws InterruptedException {
        prepare(ctx);
        List<int[]> cells = cells(LAKES[MIRRORMERE]);
        WaterTestHooks.reset();
        int[] alone = levels(cells);
        WaterTestHooks.reset();
        CountDownLatch go = new CountDownLatch(1);
        AtomicReferenceArray<Throwable> failed = new AtomicReferenceArray<>(THREADS);
        List<Thread> threads = new ArrayList<>();
        for (int t = 0; t < THREADS; t++) {
            List<int[]> order = new ArrayList<>(cells);
            Collections.shuffle(order, new Random(SHUFFLE_SEED + t));
            int slot = t;
            Thread thread = new Thread(() -> {
                try {
                    go.await();
                    for (int[] c : order) WaterTestHooks.levelOf(c[0], c[1]);
                } catch (InterruptedException | RuntimeException e) {
                    failed.set(slot, e);
                }
            }, "lake-levelling-test-" + t);
            thread.setDaemon(true);
            threads.add(thread);
            thread.start();
        }
        go.countDown();
        for (Thread thread : threads) thread.join(TimeUnit.SECONDS.toMillis(WAIT_SECONDS * 6));
        for (int t = 0; t < THREADS; t++) ctx.assertTrue(failed.get(t) == null, "a levelling thread failed: " + failed.get(t));
        for (Thread thread : threads) ctx.assertFalse(thread.isAlive(), "a levelling thread never finished");
        ctx.assertTrue(Arrays.equals(alone, levels(cells)), "threads levelled Mirrormere differently from one thread alone");
        ctx.assertTrue(repeats() == 0, "a body was levelled more than once: " + repeats() + " repeats");
        ctx.complete();
    }

    @GameTest(maxTicks = 2400)
    public void touchOrderChangesNothing(TestContext ctx) {
        prepare(ctx);
        for (int[] lake : LAKES) {
            List<int[]> east = cells(lake);
            List<int[]> south = new ArrayList<>(east);
            south.sort((p, q) -> q[1] != p[1] ? Integer.compare(q[1], p[1]) : Integer.compare(p[0], q[0]));
            List<int[]> shuffled = new ArrayList<>(east);
            Collections.shuffle(shuffled, new Random(SHUFFLE_SEED));
            int[] firstLevels = null;
            int[] firstWater = null;
            for (List<int[]> order : List.of(east, south, shuffled)) {
                WaterTestHooks.reset();
                for (int[] c : order) WaterTestHooks.levelOf(c[0], c[1]);
                int[] cellLevels = levels(east);
                int[] water = water(lake, order);
                if (firstLevels == null) {
                    firstLevels = cellLevels;
                    firstWater = water;
                    continue;
                }
                ctx.assertTrue(Arrays.equals(firstLevels, cellLevels), "cell levels at x " + lake[0] + ", z " + lake[1] + " depend on the order cells were first reached");
                ctx.assertTrue(Arrays.equals(firstWater, water), "outlet water at x " + lake[0] + ", z " + lake[1] + " depends on the order cells were first reached");
            }
        }
        ctx.complete();
    }

    // outlet water (as float bits, NaN included) at every stride column of the window, read cell by cell in the order given
    private static int[] water(int[] lake, List<int[]> order) {
        int size = WaterTestHooks.cellSize(), x0 = lake[0] - lake[2], z0 = lake[1] - lake[2];
        int side = lake[2] * 2 / STRIDE + 1;
        int[] out = new int[side * side];
        for (int[] c : order)
            for (int j = 0; j < size * size; j += STRIDE) {
                int x = c[0] * size + j % size, z = c[1] * size + j / size;
                int i = (x - x0) / STRIDE, k = (z - z0) / STRIDE;
                boolean onGrid = (x - x0) % STRIDE == 0 && (z - z0) % STRIDE == 0;
                if (onGrid && i >= 0 && k >= 0 && i < side && k < side) out[k * side + i] = Float.floatToIntBits(WaterTestHooks.outletWater(x, z));
            }
        return out;
    }

    @GameTest(maxTicks = 2400)
    public void failedLakeIsRetried(TestContext ctx) throws InterruptedException {
        prepare(ctx);
        int size = WaterTestHooks.cellSize();
        int ci = Math.floorDiv(LAKES[MIRRORMERE][0], size), ck = Math.floorDiv(LAKES[MIRRORMERE][1], size);
        WaterTestHooks.reset();
        int expected = WaterTestHooks.levelOf(ci, ck);
        ctx.assertTrue(expected != Integer.MIN_VALUE, "Mirrormere's centre cell holds no lake level");
        WaterTestHooks.reset();
        CountDownLatch claimed = new CountDownLatch(1), waiting = new CountDownLatch(1);
        AtomicBoolean armed = new AtomicBoolean(true);
        Throwable[] seen = new Throwable[2];
        Thread owner = new Thread(() -> seen[0] = attempt(ci, ck), "lake-levelling-owner");
        Thread waiter = new Thread(() -> seen[1] = attempt(ci, ck), "lake-levelling-waiter");
        WaterTestHooks.setHook(new WaterTestHooks.Hook() {
            @Override
            public void levelling(int bodyKey) {
                if (Thread.currentThread() != owner || !armed.compareAndSet(true, false)) return;
                claimed.countDown();
                try {
                    waiting.await(WAIT_SECONDS, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                throw new IllegalStateException("levelling failed on purpose");
            }

            @Override
            public void joining(int bodyKey) {
                if (Thread.currentThread() == waiter) waiting.countDown();
            }
        });
        try {
            owner.setDaemon(true);
            waiter.setDaemon(true);
            owner.start();
            ctx.assertTrue(claimed.await(WAIT_SECONDS, TimeUnit.SECONDS), "the owner never claimed the lake");
            waiter.start();
            owner.join(TimeUnit.SECONDS.toMillis(WAIT_SECONDS));
            waiter.join(TimeUnit.SECONDS.toMillis(WAIT_SECONDS));
        } finally {
            WaterTestHooks.setHook(null);
        }
        ctx.assertFalse(owner.isAlive() || waiter.isAlive(), "a thread hung on the failed lake");
        ctx.assertTrue(seen[0] instanceof IllegalStateException, "the owner did not fail as told: " + seen[0]);
        ctx.assertTrue(seen[1] instanceof CompletionException && seen[1].getCause() instanceof IllegalStateException,
            "the waiting thread did not get the owner's failure: " + seen[1]);
        ctx.assertTrue(WaterTestHooks.levelOf(ci, ck) == expected, "the lake did not level cleanly after the failure");
        ctx.assertTrue(repeats() == 0, "the retried lake was recorded twice");
        ctx.complete();
    }

    // levels one cell, handing back what it threw
    private static Throwable attempt(int ci, int ck) {
        try {
            WaterTestHooks.levelOf(ci, ck);
            return null;
        } catch (RuntimeException e) {
            return e;
        }
    }
}

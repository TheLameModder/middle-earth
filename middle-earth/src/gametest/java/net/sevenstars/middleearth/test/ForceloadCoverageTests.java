package net.sevenstars.middleearth.test;

import it.unimi.dsi.fastutil.longs.LongSet;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkStatus;
import net.sevenstars.middleearth.perf.ChunkWait;
import net.sevenstars.middleearth.perf.ForceloadPrefetch;
import net.sevenstars.middleearth.perf.GenTraffic;
import net.sevenstars.middleearth.perf.SaveLanes;
import net.sevenstars.middleearth.perf.pregen.Pregen;

import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.locks.LockSupport;

/**
 * /forceload add in the Middle-earth dimension: every chunk of the area is forced and fully generated when the command
 * returns, with or without the prefetch and the wide lanes (run once with -Dmiddleearth.genWaitWide=false
 * -Dmiddleearth.forceloadPrefetch=false as well), and /forceload remove lets them all go. Also the lane math's brakes.
 */
public class ForceloadCoverageTests {
    // chunks 3200..3207 x 2700..2707, in region 100,84: away from what the other tests generate
    private static final int X0 = 3200, Z0 = 2700, SIDE = 8;
    private static final long PREFETCH_LIMIT_NS = 60_000_000_000L;

    @GameTest(maxTicks = 400)
    public void forceloadAreaIsComplete(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        ServerWorld world = Pregen.world(server);
        if (world == null) {
            net.sevenstars.middleearth.MiddleEarth.LOGGER.logWarn("Skipped: no Middle-earth world on this test server");
            context.complete();
            return;
        }
        TestRegions.clear(context, world, X0 >> 5, Z0 >> 5);
        String area = (X0 * 16) + " " + (Z0 * 16) + " " + ((X0 + SIDE) * 16 - 1) + " " + ((Z0 + SIDE) * 16 - 1);
        long start = System.nanoTime();
        server.getCommandManager().parseAndExecute(server.getCommandSource().withWorld(world), "forceload add " + area);
        long took = (System.nanoTime() - start) / 1_000_000;
        net.sevenstars.middleearth.MiddleEarth.LOGGER.logInfoMsg("[forceload] " + SIDE * SIDE + " chunks in " + took + " ms");

        context.assertFalse(ChunkWait.parkedFor(0), "the server thread is not marked as waiting once the command returns");
        LongSet forced = world.getForcedChunks();
        for (int x = X0; x < X0 + SIDE; x++) {
            for (int z = Z0; z < Z0 + SIDE; z++) {
                context.assertTrue(forced.contains(ChunkPos.toLong(x, z)), "chunk " + x + "," + z + " is forced");
                context.assertTrue(world.getChunkManager().getWorldChunk(x, z) != null, "chunk " + x + "," + z + " is loaded and finished");
            }
        }

        server.getCommandManager().parseAndExecute(server.getCommandSource().withWorld(world), "forceload remove " + area);
        LongSet after = world.getForcedChunks();
        for (int x = X0; x < X0 + SIDE; x++)
            for (int z = Z0; z < Z0 + SIDE; z++)
                context.assertFalse(after.contains(ChunkPos.toLong(x, z)), "chunk " + x + "," + z + " is no longer forced");
        context.complete();
    }

    // the prefetch ticket alone, radius 0: the chunks it asks for must reach full status, or the batch only
    // pre-generates part of the way. Chunks 3328..3331 x 2700..2703, region 104,84: clear of the chunks round the
    // forced area, which may still be waiting to be saved. Waits as the command does, on the server thread and running
    // its chunk work, so no tick passes and neither the tickets' expiry nor another test's /forceload can drop them
    @GameTest(maxTicks = 400)
    public void prefetchReachesFull(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        ServerWorld world = Pregen.world(server);
        if (world == null) {
            net.sevenstars.middleearth.MiddleEarth.LOGGER.logWarn("Skipped: no Middle-earth world on this test server");
            context.complete();
            return;
        }
        int x0 = 3328, z0 = 2700, side = 4;
        TestRegions.clear(context, world, x0 >> 5, z0 >> 5);
        context.assertTrue(ForceloadPrefetch.ask(world, x0, z0, x0 + side - 1, z0 + side - 1), "the area is asked for");
        long start = System.nanoTime();
        while (!allFull(world, x0, z0, side) && System.nanoTime() - start < PREFETCH_LIMIT_NS) {
            if (!world.getChunkManager().executeQueuedTasks()) LockSupport.parkNanos(1_000_000L);
        }
        boolean all = allFull(world, x0, z0, side);
        Map<String, Integer> statuses = statuses(world, x0, z0, side);
        net.sevenstars.middleearth.MiddleEarth.LOGGER.logInfoMsg("[prefetch] after " + (System.nanoTime() - start) / 1_000_000 + " ms: " + statuses);
        ForceloadPrefetch.release();
        context.assertTrue(all, "every prefetched chunk reaches full status (reached " + statuses + ")");
        context.complete();
    }

    private static boolean allFull(ServerWorld world, int x0, int z0, int side) {
        for (int x = x0; x < x0 + side; x++) {
            for (int z = z0; z < z0 + side; z++) {
                if (world.getChunkManager().getWorldChunk(x, z) == null) return false;
            }
        }
        return true;
    }

    private static Map<String, Integer> statuses(ServerWorld world, int x0, int z0, int side) {
        Map<String, Integer> statuses = new TreeMap<>();
        for (int x = x0; x < x0 + side; x++) {
            for (int z = z0; z < z0 + side; z++) {
                Chunk chunk = world.getChunkManager().getChunk(x, z, ChunkStatus.EMPTY, false);
                statuses.merge(chunk == null ? "none" : chunk.getStatus().toString(), 1, Integer::sum);
            }
        }
        return statuses;
    }

    @GameTest
    public void laneBrakes(TestContext context) {
        int min = 2, max = 16;
        // calm, with work waiting: one more lane, and every lane while parked
        check(context, GenTraffic.laneTargets(6, null, false, false, 0.3, 0, false, 100, min, max), 7, max, "calm");
        // a busy collector holds the lanes over 15% and closes two over 30%; either way parked stays at that width
        check(context, GenTraffic.laneTargets(6, null, false, false, 0.3, 0.2, false, 100, min, max), 6, 6, "collector over 15%");
        check(context, GenTraffic.laneTargets(6, null, false, false, 0.3, 0.35, false, 100, min, max), 4, 4, "collector over 30%");
        check(context, GenTraffic.laneTargets(3, null, false, false, 0.3, 0.35, false, 100, min, max), 2, 2, "never under the minimum");
        // the old generation: over 75% stops the wide lanes, over 90% halves
        check(context, GenTraffic.laneTargets(6, null, false, false, 0.8, 0, false, 100, min, max), 7, 7, "old gen over 75%");
        check(context, GenTraffic.laneTargets(6, null, false, false, 0.95, 0, false, 100, min, max), 3, 3, "old gen over 90%");
        // a save backlog closes two and stops the wide lanes
        check(context, GenTraffic.laneTargets(6, null, false, true, 0.3, 0, false, 100, min, max), 4, 4, "saves behind");
        // late ticks close two, but time parked isn't lag, so parked still opens every lane
        check(context, GenTraffic.laneTargets(6, null, true, false, 0.3, 0, false, 100, min, max), 4, max, "late ticks");
        // under the core budget the lanes are its permits
        check(context, GenTraffic.laneTargets(6, new int[]{2, 1, 1}, false, false, 0.3, 0, false, 100, min, max), 4, max, "core budget");
        // nothing waiting: no new lane
        check(context, GenTraffic.laneTargets(6, null, false, false, 0.3, 0, false, 3, min, max), 6, max, "idle");
        // a compress brake that lasts holds the wide lanes, but doesn't close any
        check(context, GenTraffic.laneTargets(6, null, false, false, 0.3, 0, true, 100, min, max), 7, 7, "lasting compress brake");
        context.complete();
    }

    @GameTest
    public void compressLanes(TestContext context) {
        // the brake: a burst of collections held up by JNI critical regions, or a busy collector while old gen has room
        context.assertTrue(!SaveLanes.brake(0.10, 1, 0.5), "calm collector: no brake");
        context.assertTrue(SaveLanes.brake(0.20, 0, 0.5), "collector over 15% with old gen at half: brake");
        context.assertTrue(!SaveLanes.brake(0.40, 0, 0.9), "busy collector on a full heap: no brake, saves free memory");
        context.assertTrue(SaveLanes.brake(0.0, 2, 0.9), "two GCLocker collections in a window: brake, full heap or not");
        // every combination of locker burst, collector share and old gen (room, either side of 70%, full): compress
        // brakes only while old gen has room (or on a locker burst); generation holds on the same signs at any old gen
        long[] lockers = {0, 1, 2, 5};
        double[] shares = {0.0, 0.15, 0.16, 0.40, 0.99};
        double[] olds = {0.10, 0.69, 0.70, 0.89, 0.90, 1.00};
        for (long locker : lockers)
            for (double gc : shares) {
                boolean busy = locker >= 2 || gc > 0.15;
                context.assertTrue(SaveLanes.genHold(gc, locker) == busy, "generation hold at locker " + locker + ", gc " + gc);
                for (double old : olds) {
                    boolean expected = locker >= 2 || gc > 0.15 && old < 0.70;
                    context.assertTrue(SaveLanes.brake(gc, locker, old) == expected,
                            "compress brake at locker " + locker + ", gc " + gc + ", old gen " + old);
                }
            }
        // braked: one fewer each window, never below one
        context.assertEquals(5, SaveLanes.compressTarget(6, 8, true, true), "braked narrows even with saves queued");
        context.assertEquals(1, SaveLanes.compressTarget(1, 8, true, false), "never below one");
        // calm: widen while saves queue, up to the saver threads; hold otherwise
        context.assertEquals(7, SaveLanes.compressTarget(6, 8, false, true), "calm with saves queued widens");
        context.assertEquals(8, SaveLanes.compressTarget(8, 8, false, true), "never past the saver threads");
        context.assertEquals(6, SaveLanes.compressTarget(6, 8, false, false), "calm and idle holds");
        context.complete();
    }

    private static void check(TestContext context, long targets, int lanes, int wide, String what) {
        context.assertEquals(lanes, (int) (targets >>> 32), what + ": lanes");
        context.assertEquals(wide, (int) targets, what + ": lanes while parked");
    }
}

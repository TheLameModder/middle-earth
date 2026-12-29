package net.sevenstars.middleearth.test;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Blocks;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.sevenstars.middleearth.mixin.perf.ServerChunkLoadingManagerAccessor;
import net.sevenstars.middleearth.perf.AutosavePacing;
import net.sevenstars.middleearth.perf.GenTraffic;
import net.sevenstars.middleearth.perf.HolderStats;
import net.sevenstars.middleearth.perf.SaveLanes;
import net.sevenstars.middleearth.perf.UnloadPacing;

import java.util.ArrayList;
import java.util.List;
import java.util.Queue;

/**
 * Unload pacing: while the disk is behind, queued unloads stay queued, even past vanilla's backlog of 2000; past the
 * ceiling the oldest go on a slice a tick, generation is held, and the queue stops growing; and once the disk keeps up
 * again every held unload runs, once each and in the order queued, and the chunks they unload are on disk. Also the
 * holder counts (-Dmiddleearth.holderStats) read the world.
 */
public class UnloadPacingTests {
    private static final int SAVES_IN_FLIGHT_CAP = 256;
    private static final int SLICE = UnloadPacing.SLICE;
    // unloads queued past the ceiling, enough for a few slices
    private static final int OVER_CEILING = 3 * SLICE + 10;
    // ticks the disk is held behind, each checked, and the least wall time, so the lane timer (every 500 ms) sees it
    private static final int HELD_TICKS = 40;
    private static final long HELD_NANOS = 1_500_000_000L;
    // a square of chunks far from the test area, each marked and then unloaded while the disk is held
    private static final int MARKED_SIDE = 4;
    private static final int MARKED_OFFSET_CHUNKS = 300;
    // the test server ticks as fast as it can, so waits are bounded by wall time and the tick limit is only a backstop
    private static final long DRAIN_NANOS = 120_000_000_000L;
    private static final int BACKSTOP_TICKS = 100_000_000;

    @GameTest
    public void drainFollowsTheDisk(TestContext context) {
        int backlog = UnloadPacing.VANILLA_BACKLOG;
        int ceiling = UnloadPacing.ceiling(backlog);
        UnloadPacing pacing = new UnloadPacing(SAVES_IN_FLIGHT_CAP);
        context.assertTrue(pacing.startDrain(backlog + 500, backlog, false) == 500, "a disk keeping up did not run vanilla's excess");
        context.assertTrue(pacing.mayRun(backlog + 500, backlog, false, 0), "a disk keeping up held an unload");
        context.assertFalse(pacing.mayRun(backlog + 499, backlog, true, 0), "the forced drain ran on as the disk fell behind");

        context.assertTrue(pacing.startDrain(ceiling, backlog, true) == 0, "a held disk forced unloads under the ceiling");
        context.assertFalse(pacing.mayRun(ceiling, backlog, true, 0), "a held disk ran an unload under the ceiling");

        context.assertTrue(pacing.startDrain(ceiling + 1000, backlog, true) == SLICE, "the slice past the ceiling is not SLICE");
        for (int i = 0; i < SLICE; i++)
            context.assertTrue(pacing.mayRun(ceiling + 1000 - i, backlog, true, 0), "the slice stopped after " + i);
        context.assertFalse(pacing.mayRun(ceiling + 1000 - SLICE, backlog, true, 0), "an unload ran past its slice");

        context.assertTrue(pacing.startDrain(ceiling + 3, backlog, true) == 3, "the slice went below the ceiling");
        pacing.startDrain(ceiling + 1000, backlog, true);
        context.assertFalse(pacing.mayRun(ceiling + 1000, backlog, true, SAVES_IN_FLIGHT_CAP + SLICE),
                "a slice ran with the cap and a slice in flight");
        context.assertTrue(UnloadPacing.ceiling(UnloadPacing.backlog(true)) < ceiling, "the ceiling did not drop with old gen filling");
        context.complete();
    }

    // the holder counts the bench reads: the test area's own chunk is loaded and full, so the line counts at least it
    @GameTest
    public void holderStatsCountTheWorld(TestContext context) {
        context.getWorld().getWorldChunk(context.getAbsolutePos(BlockPos.ORIGIN));
        String line = HolderStats.describe(manager(context.getWorld()));
        context.assertTrue(line.startsWith("holders ") && !line.contains(": full 0,"), "the holder line missed the loaded chunks: " + line);
        context.assertTrue(line.contains("unload queue ") && line.contains("saves in flight "), "the holder line is missing a count: " + line);
        context.complete();
    }

    // runs in a batch of its own: holding the disk behind holds every unload on the server
    @GameTest(maxTicks = BACKSTOP_TICKS, environment = "middle-earth-test:unload_held")
    public void heldUnloadsRunInOrderAndWrite(TestContext context) {
        ServerWorld world = context.getWorld();
        ServerChunkLoadingManagerAccessor manager = manager(world);
        Queue<Runnable> queue = manager.middleearth$getUnloadTaskQueue();
        BlockPos origin = context.getAbsolutePos(BlockPos.ORIGIN);
        ChunkPos corner = new ChunkPos((origin.getX() >> 4) + MARKED_OFFSET_CHUNKS, (origin.getZ() >> 4) + MARKED_OFFSET_CHUNKS);
        List<ChunkPos> marked = new ArrayList<>();
        IntArrayList ran = new IntArrayList(); // stand-in unloads, by queue order, as they run
        int[] queued = new int[1], ticks = new int[1], ranBefore = new int[1], queueAtHold = new int[1];
        long[] forcedBefore = new long[1], deadline = new long[1], heldAt = new long[1];
        boolean[] over = new boolean[1], generationHeld = new boolean[1];
        String[] broke = new String[1];
        context.createTimedTaskRunner()
                .createAndAddReported(() -> markChunks(world, corner, marked))
                .createAndAddReported(() -> {
                    AutosavePacing.forceDiskBehind(true);
                    forcedBefore[0] = UnloadPacing.forcedSoFar();
                    queued[0] = Math.max(0, ceiling() - queue.size()) + OVER_CEILING;
                    for (int i = 0; i < queued[0]; i++) {
                        int index = i;
                        queue.add(() -> ran.add(index));
                    }
                    for (ChunkPos pos : marked) world.setChunkForced(pos.x, pos.z, false);
                    queueAtHold[0] = queue.size();
                    heldAt[0] = System.nanoTime();
                    deadline[0] = heldAt[0] + DRAIN_NANOS;
                })
                // retried once a tick; a broken rule is kept for the next step, which first lets the disk go
                .createAndAdd(() -> {
                    if (broke[0] == null) broke[0] = heldRuleBroken(manager, queue, ran.size() - ranBefore[0]);
                    ranBefore[0] = ran.size();
                    over[0] |= UnloadPacing.queueOver();
                    generationHeld[0] |= SaveLanes.unloadQueueHeld();
                    boolean longEnough = ++ticks[0] >= HELD_TICKS && System.nanoTime() - heldAt[0] >= HELD_NANOS;
                    context.assertTrue(broke[0] != null || longEnough || System.nanoTime() > deadline[0], "waiting");
                })
                .createAndAddReported(() -> {
                    AutosavePacing.forceDiskBehind(false);
                    // the message is built even when the check passes, so it is never null
                    context.assertTrue(broke[0] == null, broke[0] == null ? "no rule broken" : broke[0]);
                    context.assertTrue(ticks[0] >= HELD_TICKS, "the hold ran out of wall time after " + ticks[0] + " ticks");
                    context.assertTrue(UnloadPacing.forcedSoFar() - forcedBefore[0] >= OVER_CEILING, "the ceiling let fewer through than it was over by");
                    context.assertTrue(over[0], "a queue over its ceiling was not reported over");
                    // the lane timer acts on it only where it runs (wide generation lanes)
                    context.assertTrue(generationHeld[0] || !GenTraffic.laneTimerRunning(), "a queue over its ceiling did not hold generation");
                    context.assertTrue(queue.size() <= queueAtHold[0], "the held queue grew from " + queueAtHold[0] + " to " + queue.size());
                    for (ChunkPos pos : marked)
                        context.assertFalse(unloaded(world, manager, pos), "a chunk queued behind the held unloads unloaded early " + pos);
                    deadline[0] = System.nanoTime() + DRAIN_NANOS;
                })
                .createAndAdd(() -> context.assertTrue(drained(world, manager, ran, queued[0], marked) || System.nanoTime() > deadline[0], "waiting"))
                .createAndAddReported(() -> {
                    context.assertTrue(ran.size() == queued[0], ran.size() + " of " + queued[0] + " held unloads ran");
                    for (int i = 0; i < ran.size(); i++)
                        context.assertTrue(ran.getInt(i) == i, "held unloads ran out of order at " + i + ": " + ran.getInt(i));
                    for (ChunkPos pos : marked)
                        context.assertTrue(unloaded(world, manager, pos), "a marked chunk never unloaded " + pos);
                    // only then reload: loading one marked chunk gives its marked neighbours holders again
                    for (ChunkPos pos : marked) {
                        // back from disk: the marker is there only if the held unload wrote it
                        context.assertTrue(world.getChunk(pos.x, pos.z).getBlockState(marker(world, pos)).isOf(Blocks.GOLD_BLOCK),
                                "a marked chunk came back from disk without its marker " + pos);
                    }
                })
                .completeIfSuccessful();
    }

    // force-loads the square and changes one block in each chunk, so each needs saving when it unloads
    private static void markChunks(ServerWorld world, ChunkPos corner, List<ChunkPos> marked) {
        for (int dz = 0; dz < MARKED_SIDE; dz++)
            for (int dx = 0; dx < MARKED_SIDE; dx++) {
                ChunkPos pos = new ChunkPos(corner.x + dx, corner.z + dz);
                world.setChunkForced(pos.x, pos.z, true);
                world.getChunk(pos.x, pos.z);
                world.setBlockState(marker(world, pos), Blocks.GOLD_BLOCK.getDefaultState());
                marked.add(pos);
            }
    }

    private static BlockPos marker(ServerWorld world, ChunkPos pos) {
        return new BlockPos(pos.getStartX() + 8, world.getBottomY() + 1, pos.getStartZ() + 8);
    }

    // one held tick's rules; null when all hold
    private static String heldRuleBroken(ServerChunkLoadingManagerAccessor manager, Queue<Runnable> queue, int ranThisTick) {
        if (ranThisTick > SLICE) return ranThisTick + " held unloads ran in one tick, past the slice of " + SLICE;
        if (queue.size() < ceiling()) return "a held queue drained to " + queue.size() + ", under the ceiling of " + ceiling();
        int inFlight = manager.middleearth$getChunksBeingSavedCount().get();
        if (inFlight > SAVES_IN_FLIGHT_CAP + SLICE) return inFlight + " saves in flight while held, past the cap and a slice";
        return null;
    }

    private static boolean drained(ServerWorld world, ServerChunkLoadingManagerAccessor manager, IntArrayList ran, int queued, List<ChunkPos> marked) {
        if (ran.size() < queued || manager.middleearth$getChunksBeingSavedCount().get() > 0) return false;
        for (ChunkPos pos : marked) if (!unloaded(world, manager, pos)) return false;
        return true;
    }

    // out of the loaded holders and out of those waiting to unload: its unload ran
    private static boolean unloaded(ServerWorld world, ServerChunkLoadingManagerAccessor manager, ChunkPos pos) {
        return !manager.middleearth$getChunksToUnload().containsKey(pos.toLong())
                && world.getChunkManager().chunkLoadingManager.getCurrentChunkHolder(pos.toLong()) == null;
    }

    private static int ceiling() {
        return UnloadPacing.ceiling(UnloadPacing.backlog(GenTraffic.heldChunksTight()));
    }

    private static ServerChunkLoadingManagerAccessor manager(ServerWorld world) {
        return (ServerChunkLoadingManagerAccessor) world.getChunkManager().chunkLoadingManager;
    }
}

package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LeavesBlock;
import net.minecraft.entity.ai.goal.PrioritizedGoal;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.sevenstars.middleearth.features.wildlife.animals.EastAnimals;
import net.sevenstars.middleearth.features.wildlife.animals.RavenEntity;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.stream.Collectors;

// Ravens on the ground move in crow hops, never a slide, and at night a raven near a tree roosts in it.
// Each test has its own environment, so no two share a batch and no raven can spot another test's tree.
// All need open sky: the goals read the heightmap, and a barrier roof would be its top.
public class RavenTests {
    private static final int FLOOR_Y = 1, SIZE = 8, CROWN_Y = 6, HOME_RANGE = 3;
    // the walled test: a low crown crossed at its top plus 2, so a wall up to the box top stands above that
    private static final int LOW_TRUNK_X = 6, LOW_CROWN_Y = 4, WALL_X = 3;
    private static final double SLIDE_SPEED_SQ = 0.03 * 0.03;
    // a flight landing coasts for a few ticks at most; a slide keeps going. The first ticks let the spawn settle
    private static final int HOPS_NEEDED = 3, SLIDE_TICKS = 5, SETTLE_TICKS = 5;
    private static final int HOP_DEADLINE = 2390, ROOST_DEADLINE = 890;

    // Only the test box's chunks are forced, and with no player near, a bird that flies past them stops ticking.
    // The runner unforces every forced chunk when the batch ends
    private static final int FORCED_CHUNKS = 2;

    private static void floor(TestContext context) {
        BlockPos centre = context.getAbsolutePos(new BlockPos(SIZE / 2, FLOOR_Y, SIZE / 2));
        for (int cx = (centre.getX() >> 4) - FORCED_CHUNKS; cx <= (centre.getX() >> 4) + FORCED_CHUNKS; cx++)
            for (int cz = (centre.getZ() >> 4) - FORCED_CHUNKS; cz <= (centre.getZ() >> 4) + FORCED_CHUNKS; cz++)
                context.getWorld().setChunkForced(cx, cz, true);
        for (int x = 0; x < SIZE; x++)
            for (int z = 0; z < SIZE; z++)
                context.setBlockState(new BlockPos(x, FLOOR_Y, z), Blocks.STONE.getDefaultState());
    }

    private static boolean isTree(BlockState state) {
        return state.isIn(BlockTags.LEAVES) || state.isIn(BlockTags.LOGS);
    }

    private static String describe(RavenEntity raven, GoalTrace trace) {
        return String.format("at %.2f %.2f %.2f, on ground %s, flying %s, speed %.3f, path %s, nav target %s, age %d, despawn counter %d, goals %s",
            raven.getX(), raven.getY(), raven.getZ(), raven.isOnGround(), raven.isInAir(), raven.getVelocity().horizontalLength(),
            raven.getNavigation().isIdle() ? "none" : "active", raven.getNavigation().getTargetPos(), raven.age, raven.getDespawnCounter(), trace);
    }

    // Which goals were running, and when that changed: the last few changes, for a failure message
    private static final class GoalTrace {
        private static final int KEEP = 16;
        private final RavenEntity raven;
        private final Deque<String> changes = new ArrayDeque<>();
        private String running = "";

        GoalTrace(RavenEntity raven) {
            this.raven = raven;
        }

        void sample(int tick) {
            String now = raven.goalSelector.getGoals().stream().filter(PrioritizedGoal::isRunning)
                .map(goal -> goal.getGoal().getClass().getSimpleName()).sorted().collect(Collectors.joining("+"));
            if (now.equals(running)) return;
            running = now;
            if (changes.size() == KEEP) changes.removeFirst();
            changes.addLast(tick + ":" + (now.isEmpty() ? "none" : now));
        }

        @Override
        public String toString() {
            return String.join(" ", changes);
        }
    }

    // A forage walk on open ground. A hop is time off the ground that doesn't count as flight; standing still
    // between hops is fine, moving while standing for several ticks is a slide. A home range keeps wander
    // flights over the floor, so the raven doesn't settle somewhere outside the test with no open ground
    @GameTest(maxTicks = 2400, environment = "middle-earth-test:raven_day", skyAccess = true)
    public void foragingRavenHopsInsteadOfSliding(TestContext context) {
        floor(context);
        BlockPos centre = new BlockPos(SIZE / 2, FLOOR_Y + 1, SIZE / 2);
        RavenEntity raven = context.spawnEntity(EastAnimals.RAVEN, centre);
        raven.setPositionTarget(context.getAbsolutePos(centre), HOME_RANGE);
        GoalTrace trace = new GoalTrace(raven);
        int[] hops = {0}, groundMoving = {0}, ticks = {0};
        boolean[] hopping = {false};
        context.runAtEveryTick(() -> {
            trace.sample(++ticks[0]);
            if (ticks[0] <= SETTLE_TICKS) return;
            boolean hop = !raven.isOnGround() && !raven.isInAir();
            if (hop && !hopping[0]) hops[0]++;
            hopping[0] = hop;
            boolean sliding = raven.isOnGround() && raven.getVelocity().horizontalLengthSquared() > SLIDE_SPEED_SQ;
            groundMoving[0] = sliding ? groundMoving[0] + 1 : 0;
            context.assertTrue(groundMoving[0] < SLIDE_TICKS, "the raven slid along the ground, " + describe(raven, trace));
            if (hops[0] >= HOPS_NEEDED) context.complete();
        });
        context.runAtTick(HOP_DEADLINE, () -> context.assertTrue(false, "only " + hops[0] + " hops on open ground, " + describe(raven, trace)));
    }

    // A tree with a wide crown over a stone floor, the raven let go under it at night: it ends up perched on top
    @GameTest(maxTicks = 900, environment = "middle-earth-test:raven_night", skyAccess = true)
    public void ravenRoostsInATreeAtNight(TestContext context) {
        floor(context);
        int trunk = SIZE / 2;
        for (int y = FLOOR_Y + 1; y < CROWN_Y; y++) context.setBlockState(new BlockPos(trunk, y, trunk), Blocks.OAK_LOG.getDefaultState());
        BlockState leaves = Blocks.OAK_LEAVES.getDefaultState().with(LeavesBlock.PERSISTENT, true);
        for (int x = 1; x < SIZE; x++)
            for (int z = 1; z < SIZE; z++)
                context.setBlockState(new BlockPos(x, CROWN_Y, z), leaves);
        expectRoost(context, context.spawnEntity(EastAnimals.RAVEN, new BlockPos(1, FLOOR_Y + 1, 1)));
    }

    // A low tree behind a stone wall that stands higher than the crossing height over the tree: the raven has to
    // route over the wall, not give the perch up
    @GameTest(maxTicks = 900, environment = "middle-earth-test:raven_night_wall", skyAccess = true)
    public void ravenRoostsBeyondATallerWall(TestContext context) {
        floor(context);
        for (int y = FLOOR_Y + 1; y < LOW_CROWN_Y; y++) context.setBlockState(new BlockPos(LOW_TRUNK_X, y, SIZE / 2), Blocks.OAK_LOG.getDefaultState());
        BlockState leaves = Blocks.OAK_LEAVES.getDefaultState().with(LeavesBlock.PERSISTENT, true);
        for (int x = LOW_TRUNK_X - 1; x <= LOW_TRUNK_X + 1; x++)
            for (int z = SIZE / 2 - 1; z <= SIZE / 2 + 1; z++)
                context.setBlockState(new BlockPos(x, LOW_CROWN_Y, z), leaves);
        for (int y = FLOOR_Y + 1; y < SIZE; y++)
            for (int z = 0; z < SIZE; z++)
                context.setBlockState(new BlockPos(WALL_X, y, z), Blocks.STONE.getDefaultState());
        expectRoost(context, context.spawnEntity(EastAnimals.RAVEN, new BlockPos(1, FLOOR_Y + 1, SIZE / 2)));
    }

    private static void expectRoost(TestContext context, RavenEntity raven) {
        GoalTrace trace = new GoalTrace(raven);
        int[] ticks = {0};
        context.runAtEveryTick(() -> {
            trace.sample(++ticks[0]);
            if (raven.isOnGround() && isTree(context.getWorld().getBlockState(raven.getBlockPos().down()))) context.complete();
        });
        context.runAtTick(ROOST_DEADLINE, () -> context.assertTrue(false, "the raven never roosted in the tree; time "
            + context.getWorld().getTimeOfDay() % 24000L + ", " + describe(raven, trace)));
    }
}

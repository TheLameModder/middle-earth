package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.sevenstars.middleearth.perf.StateFlags;

/**
 * The climbable answer kept on each block state matches the tag for every block state in the game, and a mob in a
 * ladder still climbs while one on open ground doesn't.
 */
public class ClimbableFlagTests {
    @GameTest
    public void everyStateAnswersAsTheTagDoes(TestContext context) {
        int climbable = 0;
        for (Block block : Registries.BLOCK) {
            for (BlockState state : block.getStateManager().getStates()) {
                boolean tagged = state.isIn(BlockTags.CLIMBABLE);
                context.assertTrue(StateFlags.isClimbable(state) == tagged, state + " is climbable by tag " + tagged
                        + " but its kept answer says otherwise");
                if (tagged) climbable++;
            }
        }
        context.assertTrue(climbable > 0, "no block state is climbable, so the comparison proves little");
        context.complete();
    }

    @GameTest
    public void aMobInALadderClimbs(TestContext context) {
        context.setBlockState(new BlockPos(2, 0, 2), Blocks.STONE.getDefaultState());
        context.setBlockState(new BlockPos(2, 1, 2), Blocks.LADDER.getDefaultState());
        context.setBlockState(new BlockPos(5, 0, 5), Blocks.STONE.getDefaultState());
        MobEntity inLadder = context.spawnEntity(EntityType.COW, new Vec3d(2.5, 1, 2.5));
        MobEntity onStone = context.spawnEntity(EntityType.COW, new Vec3d(5.5, 1, 5.5));
        inLadder.setAiDisabled(true);
        onStone.setAiDisabled(true);
        context.assertTrue(inLadder.isClimbing(), "a cow in a ladder doesn't climb");
        context.assertFalse(onStone.isClimbing(), "a cow on stone climbs");
        context.complete();
    }
}

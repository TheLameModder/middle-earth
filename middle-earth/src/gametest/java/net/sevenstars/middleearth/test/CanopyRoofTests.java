package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.sevenstars.middleearth.common.weather.CanopyRoof;

/**
 * The sky's roof over a column looks through leaves and water and stops at rock: a canopy or a lake overhead leaves
 * the eye under open sky, a stone roof, a cave under a tree or a flooded cave does not. Each case is one column, eye at
 * y 1, walk from the top block.
 */
public class CanopyRoofTests {
    private static final int EYE = 1;

    @GameTest
    public void leavesOverheadAreOpenSky(TestContext context) {
        BlockPos column = new BlockPos(1, 0, 1);
        fill(context, column, 4, 6, Blocks.OAK_LEAVES);
        assertRoof(context, column, 7, EYE, "leaves overhead");
        context.complete();
    }

    @GameTest
    public void stoneRoofIsARoof(TestContext context) {
        BlockPos column = new BlockPos(3, 0, 1);
        fill(context, column, 5, 5, Blocks.STONE);
        assertRoof(context, column, 6, 6, "a stone roof");
        context.complete();
    }

    @GameTest
    public void openSkyIsOpen(TestContext context) {
        BlockPos column = new BlockPos(5, 0, 1);
        assertRoof(context, column, EYE, EYE, "open sky");
        context.complete();
    }

    @GameTest
    public void caveUnderATreeIsARoof(TestContext context) {
        BlockPos column = new BlockPos(1, 0, 4);
        fill(context, column, 3, 3, Blocks.STONE);
        fill(context, column, 5, 6, Blocks.OAK_LEAVES);
        assertRoof(context, column, 7, 4, "a cave under a tree");
        context.complete();
    }

    @GameTest
    public void openWaterIsOpenSky(TestContext context) {
        BlockPos column = new BlockPos(3, 0, 4);
        fill(context, column, EYE, 6, Blocks.WATER);
        assertRoof(context, column, 7, EYE, "under open water");
        context.complete();
    }

    @GameTest
    public void waterUnderStoneIsARoof(TestContext context) {
        BlockPos column = new BlockPos(5, 0, 4);
        fill(context, column, EYE, 4, Blocks.WATER);
        fill(context, column, 5, 5, Blocks.STONE);
        assertRoof(context, column, 6, 6, "water under a stone roof");
        context.complete();
    }

    private static void fill(TestContext context, BlockPos column, int from, int to, Block block) {
        for (int y = from; y <= to; y++) context.setBlockState(column.up(y), block);
    }

    // top and the expected roof are heights inside the test area, made absolute here
    private static void assertRoof(TestContext context, BlockPos column, int top, int expected, String what) {
        BlockPos base = context.getAbsolutePos(column);
        int roof = CanopyRoof.roof(context.getWorld(), base.getX(), base.getZ(), base.getY() + top, base.getY() + EYE,
                new BlockPos.Mutable());
        context.assertTrue(roof == base.getY() + expected, what + ": roof at " + (roof - base.getY()) + ", not " + expected);
    }
}

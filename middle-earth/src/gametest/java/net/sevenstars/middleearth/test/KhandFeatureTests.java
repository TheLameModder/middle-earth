package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Blocks;
import net.minecraft.fluid.Fluids;
import net.minecraft.test.TestContext;
import net.sevenstars.middleearth.features.khand.KhandButte;

/** Khand's buttes rise only from dry, level ground and never fill water. */
public class KhandFeatureTests {
    @GameTest
    public void butteFooting(TestContext context) {
        var dry = Fluids.EMPTY.getDefaultState();
        var water = Fluids.WATER.getDefaultState();
        context.assertTrue(KhandButte.canRise(Blocks.DIRT.getDefaultState(), dry, 0), "level dry dirt should take a butte");
        context.assertTrue(KhandButte.canRise(Blocks.SANDSTONE.getDefaultState(), dry, KhandButte.MAX_UNEVEN), "sandstone at the slope limit should take a butte");
        context.assertFalse(KhandButte.canRise(Blocks.DIRT.getDefaultState(), water, 0), "a butte rose out of water on a dirt riverbed");
        context.assertFalse(KhandButte.canRise(Blocks.DIRT.getDefaultState(), dry, KhandButte.MAX_UNEVEN + 1), "a butte rose on uneven ground");
        context.assertFalse(KhandButte.canRise(Blocks.SAND.getDefaultState(), dry, 0), "a butte rose on sand");
        context.complete();
    }

    @GameTest
    public void butteLeavesWater(TestContext context) {
        context.assertFalse(KhandButte.replaceable(Blocks.WATER.getDefaultState()), "a butte would fill water");
        context.assertFalse(KhandButte.replaceable(Blocks.LAVA.getDefaultState()), "a butte would fill lava");
        context.assertFalse(KhandButte.replaceable(Blocks.SEAGRASS.getDefaultState()), "a butte would replace waterlogged seagrass");
        context.assertTrue(KhandButte.replaceable(Blocks.DIRT.getDefaultState()), "a butte should replace dirt");
        context.assertTrue(KhandButte.replaceable(Blocks.AIR.getDefaultState()), "a butte should fill air");
        context.complete();
    }
}

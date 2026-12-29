package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.registry.Registries;
import net.minecraft.test.TestContext;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.block.registration.BlockRegistryME;
import net.sevenstars.middleearth.block.registration.StoneGravelsME;
import net.sevenstars.middleearth.features.building.StoneBlockSetRegistryME;

/**
 * The five gravels cover the rocks: one rock of each group gets its gravel (pale, tan, rust, dark, and vanilla grey for
 * a rock listed nowhere), the mod keeps only its three own stone gravels, and the marbles are gone.
 */
public class StoneGravelTests {
    @GameTest
    public void eachRockGroupGetsItsGravel(TestContext context) {
        assertGravel(context, StoneBlockSetRegistryME.CHALK_SET.baseBlocks.base(), StoneGravelsME.CHALK.gravel());
        assertGravel(context, Blocks.CALCITE, StoneGravelsME.CHALK.gravel());
        assertGravel(context, StoneBlockSetRegistryME.GALONN_SET.baseBlocks.base(), StoneGravelsME.LIMESTONE.gravel());
        assertGravel(context, Blocks.SANDSTONE, StoneGravelsME.LIMESTONE.gravel());
        assertGravel(context, StoneBlockSetRegistryME.HEMATITE_SET.baseBlocks.base(), StoneGravelsME.IRONSTONE.gravel());
        assertGravel(context, Blocks.GRANITE, StoneGravelsME.IRONSTONE.gravel());
        assertGravel(context, Blocks.BASALT, BlockRegistryME.ASHEN_GRAVEL);
        assertGravel(context, StoneBlockSetRegistryME.NURGON_SET.baseBlocks.base(), BlockRegistryME.ASHEN_GRAVEL);
        assertGravel(context, StoneBlockSetRegistryME.SLATE_SET.baseBlocks.base(), null);
        assertGravel(context, Blocks.STONE, null);
        context.complete();
    }

    // gravel spots place full blocks; the layers exist beside each gravel for building and are crafted from it
    @GameTest
    public void everyGravelHasItsLayer(TestContext context) {
        context.assertTrue(BlockRegistryME.GRAVEL_LAYER != null && BlockRegistryME.ASHEN_GRAVEL_LAYER != null, "a vanilla or ashen layer is missing");
        for (StoneGravelsME.Gravel g : StoneGravelsME.ALL) {
            context.assertTrue(g.layer() != null, g.gravel() + " has no layer");
        }
        context.complete();
    }

    @GameTest
    public void onlyTheKeptStoneGravelsAndNoMarblesAreRegistered(TestContext context) {
        context.assertTrue(StoneGravelsME.ALL.size() == 3, "stone gravels: " + StoneGravelsME.ALL.size() + ", not 3");
        for (String gone : new String[]{"slate_gravel", "gneiss_gravel", "basalt_gravel", "quartzite_gravel", "blue_tuff_gravel",
                "green_tuff_gravel", "gneiss_gravel_layer", "blue_marble", "green_marble", "red_marble"}) {
            context.assertFalse(Registries.BLOCK.containsId(MiddleEarth.id(gone)), gone + " is still registered");
        }
        context.complete();
    }

    private static void assertGravel(TestContext context, Block rock, Block expected) {
        Block gravel = StoneGravelsME.gravelFor(rock);
        context.assertTrue(gravel == expected, "over " + rock + " lies " + gravel + ", not " + (expected == null ? "vanilla gravel" : expected));
    }
}

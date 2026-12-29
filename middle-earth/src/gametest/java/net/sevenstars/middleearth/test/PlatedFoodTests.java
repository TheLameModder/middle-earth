package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Blocks;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.gen.feature.util.FeatureContext;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.cooking.CookingBlocks;
import net.sevenstars.middleearth.features.cooking.block.plate.PlateBlockEntity;
import net.sevenstars.middleearth.features.generation.gen.FeatureRegistryME;
import net.sevenstars.middleearth.features.generation.worldfeatures.platedfood.PlatedFoodFeatureConfig;

import java.util.Optional;

/**
 * A worldgen plate: the feature only records its loot table, touching nothing a worldgen region lacks, and the plate
 * fills itself from that table on its first server tick.
 */
public class PlatedFoodTests {
    private static final BlockPos PLATE = new BlockPos(1, 2, 1);
    private static final int FILL_TICKS = 5;

    @GameTest
    public void featurePlateFillsOnItsFirstTick(TestContext context) {
        ServerWorld world = context.getWorld();
        context.setBlockState(PLATE.down(), Blocks.STONE.getDefaultState());
        PlatedFoodFeatureConfig config = new PlatedFoodFeatureConfig(CookingBlocks.CERAMIC_PLATE.getDefaultState(),
            MiddleEarth.id("structures/shire/plated_food"));
        BlockPos at = context.getAbsolutePos(PLATE);
        FeatureRegistryME.PLATED_FOOD.generate(new FeatureContext<>(Optional.empty(), world,
            world.getChunkManager().getChunkGenerator(), world.getRandom(), at, config));
        PlateBlockEntity plate = (PlateBlockEntity) world.getBlockEntity(at);
        context.assertTrue(plate != null && plate.isBlockPlaced(), "the feature sets a plate down with its loot table pending");
        context.assertTrue(plate.getStack().isEmpty(), "no loot is rolled during generation");
        context.waitAndRun(FILL_TICKS, () -> {
            context.assertFalse(plate.getStack().isEmpty(), "the plate fills from its table on a server tick");
            context.assertFalse(plate.isBlockPlaced(), "the table is rolled once");
            context.complete();
        });
    }
}

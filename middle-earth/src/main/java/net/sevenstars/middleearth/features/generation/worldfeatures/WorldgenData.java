package net.sevenstars.middleearth.features.generation.worldfeatures;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.fluid.Fluids;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;
import net.minecraft.util.math.intprovider.ConstantIntProvider;
import net.minecraft.util.math.intprovider.IntProvider;
import net.minecraft.world.Heightmap;
import net.minecraft.world.gen.blockpredicate.BlockPredicate;
import net.minecraft.world.gen.feature.ConfiguredFeature;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.PlacedFeature;
import net.minecraft.world.gen.feature.PlacedFeatures;
import net.minecraft.world.gen.feature.RandomPatchFeatureConfig;
import net.minecraft.world.gen.feature.SimpleBlockFeatureConfig;
import net.minecraft.world.gen.placementmodifier.BiomePlacementModifier;
import net.minecraft.world.gen.placementmodifier.BlockFilterPlacementModifier;
import net.minecraft.world.gen.placementmodifier.CountPlacementModifier;
import net.minecraft.world.gen.placementmodifier.HeightmapPlacementModifier;
import net.minecraft.world.gen.placementmodifier.PlacementModifier;
import net.minecraft.world.gen.placementmodifier.RarityFilterPlacementModifier;
import net.minecraft.world.gen.placementmodifier.SquarePlacementModifier;
import net.minecraft.world.gen.stateprovider.BlockStateProvider;
import net.sevenstars.middleearth.MiddleEarth;

import java.util.ArrayList;
import java.util.List;

/**
 * Shared pieces for the world features that their own feature packages register at datagen: keys, single-plant patches
 * and the usual surface placements.
 */
public final class WorldgenData {
    private WorldgenData() {
    }

    public static RegistryKey<ConfiguredFeature<?, ?>> configured(String name) {
        return RegistryKey.of(RegistryKeys.CONFIGURED_FEATURE, MiddleEarth.id(name));
    }

    public static RegistryKey<PlacedFeature> placed(String name) {
        return RegistryKey.of(RegistryKeys.PLACED_FEATURE, MiddleEarth.id(name));
    }

    /** a patch of one plant, each spot air and able to hold it */
    public static RandomPatchFeatureConfig patch(BlockState plant, int tries, int xzSpread, int ySpread) {
        return patch(plant, tries, xzSpread, ySpread, List.of(open(), BlockPredicate.wouldSurvive(plant, BlockPos.ORIGIN)));
    }

    /** as patch, but each spot also has water beside it, a block down, at most reach blocks away along the four sides */
    public static RandomPatchFeatureConfig patchBesideWater(BlockState plant, int tries, int xzSpread, int ySpread, int reach) {
        return patch(plant, tries, xzSpread, ySpread, List.of(open(), BlockPredicate.wouldSurvive(plant, BlockPos.ORIGIN), waterBeside(reach)));
    }

    /** a patch of one plant filtered by all of the given spot rules */
    public static RandomPatchFeatureConfig patch(BlockState plant, int tries, int xzSpread, int ySpread, List<BlockPredicate> spot) {
        return new RandomPatchFeatureConfig(tries, xzSpread, ySpread, PlacedFeatures.createEntry(Feature.SIMPLE_BLOCK,
                new SimpleBlockFeatureConfig(BlockStateProvider.of(plant)), BlockFilterPlacementModifier.of(BlockPredicate.allOf(spot))));
    }

    public static BlockPredicate open() {
        return BlockPredicate.matchingBlocks(Blocks.AIR);
    }

    private static BlockPredicate waterBeside(int reach) {
        List<BlockPredicate> sides = new ArrayList<>();
        for (int d = 1; d <= reach; d++) {
            sides.add(water(d, 0));
            sides.add(water(-d, 0));
            sides.add(water(0, d));
            sides.add(water(0, -d));
        }
        return BlockPredicate.anyOf(sides.toArray(BlockPredicate[]::new));
    }

    private static BlockPredicate water(int dx, int dz) {
        return BlockPredicate.matchingFluids(new Vec3i(dx, -1, dz), Fluids.WATER);
    }

    /** one chunk in chance, at a random column on the given surface, in the biome */
    public static List<PlacementModifier> rare(int chance, Heightmap.Type surface) {
        return List.of(RarityFilterPlacementModifier.of(chance), SquarePlacementModifier.of(), HeightmapPlacementModifier.of(surface),
                BiomePlacementModifier.of());
    }

    /** count tries a chunk, each at a random column on the given surface, in the biome */
    public static List<PlacementModifier> counted(IntProvider count, Heightmap.Type surface) {
        return List.of(CountPlacementModifier.of(count), SquarePlacementModifier.of(), HeightmapPlacementModifier.of(surface),
                BiomePlacementModifier.of());
    }

    public static List<PlacementModifier> counted(int count, Heightmap.Type surface) {
        return counted(ConstantIntProvider.create(count), surface);
    }
}

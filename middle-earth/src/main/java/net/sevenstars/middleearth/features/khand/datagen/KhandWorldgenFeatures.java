package net.sevenstars.middleearth.features.khand.datagen;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.registry.Registerable;
import net.minecraft.registry.RegistryEntryLookup;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.collection.WeightedPool;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.Heightmap;
import net.minecraft.world.gen.blockpredicate.BlockPredicate;
import net.minecraft.world.gen.feature.ConfiguredFeature;
import net.minecraft.world.gen.feature.ConfiguredFeatures;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.PlacedFeature;
import net.minecraft.world.gen.feature.PlacedFeatures;
import net.minecraft.world.gen.feature.RandomPatchFeatureConfig;
import net.minecraft.world.gen.feature.SimpleBlockFeatureConfig;
import net.minecraft.world.gen.placementmodifier.BlockFilterPlacementModifier;
import net.minecraft.world.gen.stateprovider.WeightedBlockStateProvider;
import net.sevenstars.middleearth.block.special.RocksBlock;
import net.sevenstars.middleearth.features.building.StoneBlockSetRegistryME;
import net.sevenstars.middleearth.features.khand.Khand;

import java.util.List;

import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.configured;
import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.open;
import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.placed;
import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.rare;

/** Khand's world features: the war-road remains, the upland buttes and the arenite and stone rock piles. */
public final class KhandWorldgenFeatures {
    private KhandWorldgenFeatures() {
    }

    private static final int ROCK_TRIES = 6, ROCK_XZ_SPREAD = 4, ROCK_Y_SPREAD = 1;
    // weight of each pile size, smallest first, for each facing; arenite piles outnumber stone three to one
    private static final int[] ARENITE_WEIGHTS = {12, 9, 6, 3}, STONE_WEIGHTS = {4, 3, 2, 1};
    private static final int REMAINS_RARITY = 120, BUTTE_RARITY = 28, ROCKS_RARITY = 6;

    public static void bootstrapConfigured(Registerable<ConfiguredFeature<?, ?>> context) {
        ConfiguredFeatures.register(context, configured("khand_remains"), Khand.KHAND_REMAINS);
        ConfiguredFeatures.register(context, configured("khand_butte"), Khand.KHAND_BUTTE);
        WeightedPool.Builder<BlockState> piles = WeightedPool.builder();
        addPiles(piles, StoneBlockSetRegistryME.ARENITE_SET.baseBlocks.rocks(), ARENITE_WEIGHTS);
        addPiles(piles, StoneBlockSetRegistryME.STONE_SET.baseBlocks.rocks(), STONE_WEIGHTS);
        ConfiguredFeatures.register(context, configured("khand_rocks"), Feature.RANDOM_PATCH, new RandomPatchFeatureConfig(ROCK_TRIES,
                ROCK_XZ_SPREAD, ROCK_Y_SPREAD, PlacedFeatures.createEntry(Feature.SIMPLE_BLOCK, new SimpleBlockFeatureConfig(new WeightedBlockStateProvider(piles)),
                        BlockFilterPlacementModifier.of(BlockPredicate.allOf(open(), BlockPredicate.hasSturdyFace(BlockPos.ORIGIN.down(), Direction.UP))))));
    }

    private static void addPiles(WeightedPool.Builder<BlockState> piles, Block rocks, int[] weights) {
        for (int stage = 0; stage < weights.length; stage++) {
            for (Direction facing : List.of(Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST)) {
                piles.add(rocks.getDefaultState().with(RocksBlock.STAGE, stage).with(RocksBlock.FACING, facing).with(RocksBlock.WATERLOGGED, false),
                        weights[stage]);
            }
        }
    }

    public static void bootstrapPlaced(Registerable<PlacedFeature> context) {
        RegistryEntryLookup<ConfiguredFeature<?, ?>> features = context.getRegistryLookup(RegistryKeys.CONFIGURED_FEATURE);
        PlacedFeatures.register(context, placed("khand_remains"), features.getOrThrow(configured("khand_remains")),
                rare(REMAINS_RARITY, Heightmap.Type.OCEAN_FLOOR_WG));
        PlacedFeatures.register(context, placed("khand_butte"), features.getOrThrow(configured("khand_butte")),
                rare(BUTTE_RARITY, Heightmap.Type.OCEAN_FLOOR_WG));
        PlacedFeatures.register(context, placed("khand_rocks"), features.getOrThrow(configured("khand_rocks")),
                rare(ROCKS_RARITY, Heightmap.Type.MOTION_BLOCKING));
    }
}

package net.sevenstars.middleearth.features.wildlife.datagen;

import net.minecraft.block.BlockState;
import net.minecraft.registry.Registerable;
import net.minecraft.registry.RegistryEntryLookup;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.state.property.Properties;
import net.minecraft.util.collection.WeightedPool;
import net.minecraft.util.math.intprovider.ConstantIntProvider;
import net.minecraft.util.math.intprovider.IntProvider;
import net.minecraft.util.math.intprovider.UniformIntProvider;
import net.minecraft.util.math.intprovider.WeightedListIntProvider;
import net.minecraft.world.Heightmap;
import net.minecraft.world.gen.feature.ConfiguredFeature;
import net.minecraft.world.gen.feature.ConfiguredFeatures;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.PlacedFeature;
import net.minecraft.world.gen.feature.PlacedFeatures;
import net.minecraft.world.gen.placementmodifier.PlacementModifier;
import net.sevenstars.middleearth.features.generation.worldfeatures.ores.OreConfiguredFeatureRegistryME;
import net.sevenstars.middleearth.features.generation.worldfeatures.vegetation.VegetationConfiguredFeatureRegistryME;
import net.sevenstars.middleearth.features.wildlife.EastPlants;

import java.util.List;

import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.configured;
import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.counted;
import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.patch;
import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.patchBesideWater;
import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.placed;
import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.rare;

/**
 * The East's wild plant patches that EastFlora adds (configured as east/patch_*, placed as east/*), and the Brown Lands
 * ground cover that EastWildlife adds, which reuses the mod's own dirt and dry-plant features.
 */
public final class EastWorldgenFeatures {
    private EastWorldgenFeatures() {
    }

    private static final String FOLDER = "east/";
    private static final int RIPE_AGE = 3;
    // riverside and shore plants only take spots with water right beside them
    private static final int SHORE_REACH = 1;
    private static final Heightmap.Type PLANTS = Heightmap.Type.MOTION_BLOCKING, GROUND = Heightmap.Type.WORLD_SURFACE_WG;

    /** one plant's patch; waterReach 0 for any open ground */
    private record Plant(String name, BlockState plant, int tries, int xzSpread, int ySpread, int waterReach, List<PlacementModifier> placement) {
    }

    private static List<Plant> plants() {
        BlockState samphire = EastPlants.SAMPHIRE.getDefaultState();
        return List.of(
                new Plant("feather_grass", EastPlants.FEATHER_GRASS.getDefaultState(), 48, 7, 3, 0, counted(3, PLANTS)),
                new Plant("wormwood", EastPlants.WORMWOOD.getDefaultState(), 16, 6, 3, 0, counted(1, PLANTS)),
                new Plant("red_steppe_tulip", EastPlants.RED_STEPPE_TULIP.getDefaultState(), 24, 6, 3, 0, rare(6, PLANTS)),
                new Plant("yellow_steppe_tulip", EastPlants.YELLOW_STEPPE_TULIP.getDefaultState(), 24, 6, 3, 0, rare(6, PLANTS)),
                new Plant("steppe_peony", EastPlants.STEPPE_PEONY.getDefaultState(), 16, 6, 3, 0, rare(10, PLANTS)),
                new Plant("pasque_flower", EastPlants.PASQUE_FLOWER.getDefaultState(), 24, 6, 3, 0, rare(8, PLANTS)),
                new Plant("gladden", EastPlants.GLADDEN.getDefaultState(), 64, 8, 3, SHORE_REACH, counted(4, PLANTS)),
                new Plant("meadowsweet", EastPlants.MEADOWSWEET.getDefaultState(), 24, 6, 3, 0, rare(4, PLANTS)),
                new Plant("purple_loosestrife", EastPlants.PURPLE_LOOSESTRIFE.getDefaultState(), 64, 8, 3, SHORE_REACH, counted(3, PLANTS)),
                new Plant("fireweed", EastPlants.FIREWEED.getDefaultState(), 32, 7, 3, 0, counted(2, PLANTS)),
                new Plant("dog_rose_bush", ripe(EastPlants.DOG_ROSE_BUSH.getDefaultState()), 16, 5, 3, 0, rare(24, PLANTS)),
                new Plant("samphire", samphire, 48, 8, 2, SHORE_REACH, counted(4, PLANTS)),
                new Plant("sea_buckthorn_bush", ripe(EastPlants.SEA_BUCKTHORN_BUSH.getDefaultState()), 32, 7, 3, SHORE_REACH, counted(2, PLANTS)),
                // the salt flats have no water: samphire there grows on the dry crust
                new Plant("salt_pan_samphire", samphire, 24, 8, 2, 0, counted(4, PLANTS)));
    }

    // the bushes grow wild already fruiting
    private static BlockState ripe(BlockState bush) {
        return bush.with(Properties.AGE_3, RIPE_AGE);
    }

    public static void bootstrapConfigured(Registerable<ConfiguredFeature<?, ?>> context) {
        for (Plant p : plants()) {
            ConfiguredFeatures.register(context, configured(FOLDER + "patch_" + p.name()), Feature.RANDOM_PATCH, p.waterReach() > 0
                    ? patchBesideWater(p.plant(), p.tries(), p.xzSpread(), p.ySpread(), p.waterReach())
                    : patch(p.plant(), p.tries(), p.xzSpread(), p.ySpread()));
        }
    }

    public static void bootstrapPlaced(Registerable<PlacedFeature> context) {
        RegistryEntryLookup<ConfiguredFeature<?, ?>> features = context.getRegistryLookup(RegistryKeys.CONFIGURED_FEATURE);
        for (Plant p : plants()) {
            PlacedFeatures.register(context, placed(FOLDER + p.name()), features.getOrThrow(configured(FOLDER + "patch_" + p.name())), p.placement());
        }
        place(context, features, "shore_lavender", VegetationConfiguredFeatureRegistryME.PATCH_LAVENDER, rare(4, PLANTS));
        place(context, features, "brown_lands_coarse_dirt", OreConfiguredFeatureRegistryME.COARSE_DIRT_ORE, rare(3, GROUND));
        place(context, features, "brown_lands_dry_dirt", OreConfiguredFeatureRegistryME.DRY_DIRT_ORE, counted(UniformIntProvider.create(0, 1), GROUND));
        place(context, features, "brown_lands_dry_grass", VegetationConfiguredFeatureRegistryME.PATCH_DRY_GRASS, counted(UniformIntProvider.create(1, 3), GROUND));
        place(context, features, "brown_lands_dead_heather", VegetationConfiguredFeatureRegistryME.PATCH_DEAD_HEATHER, counted(noneOrOne(2), GROUND));
        place(context, features, "brown_lands_shriveled_shrub", VegetationConfiguredFeatureRegistryME.PATCH_SHRIVELED_SHRUB, counted(noneOrOne(6), GROUND));
        place(context, features, "brown_lands_small_dry_shrub", VegetationConfiguredFeatureRegistryME.PATCH_SMALL_DRY_SHRUB, counted(noneOrOne(4), GROUND));
    }

    private static void place(Registerable<PlacedFeature> context, RegistryEntryLookup<ConfiguredFeature<?, ?>> features, String name,
                              RegistryKey<ConfiguredFeature<?, ?>> feature, List<PlacementModifier> placement) {
        PlacedFeatures.register(context, placed(FOLDER + name), features.getOrThrow(feature), placement);
    }

    // one try in noneWeight + 1 chunks
    private static IntProvider noneOrOne(int noneWeight) {
        return new WeightedListIntProvider(WeightedPool.<IntProvider>builder()
                .add(ConstantIntProvider.create(0), noneWeight)
                .add(ConstantIntProvider.create(1), 1)
                .build());
    }
}

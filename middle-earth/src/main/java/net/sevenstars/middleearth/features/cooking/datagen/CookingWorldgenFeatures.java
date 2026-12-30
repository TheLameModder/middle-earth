package net.sevenstars.middleearth.features.cooking.datagen;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.registry.Registerable;
import net.minecraft.registry.RegistryEntryLookup;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.state.property.Properties;
import net.minecraft.structure.rule.BlockMatchRuleTest;
import net.minecraft.structure.rule.TagMatchRuleTest;
import net.minecraft.util.math.intprovider.ConstantIntProvider;
import net.minecraft.util.math.intprovider.UniformIntProvider;
import net.minecraft.world.Heightmap;
import net.minecraft.world.gen.YOffset;
import net.minecraft.world.gen.feature.ConfiguredFeature;
import net.minecraft.world.gen.feature.ConfiguredFeatures;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.OreFeatureConfig;
import net.minecraft.world.gen.feature.PlacedFeature;
import net.minecraft.world.gen.feature.PlacedFeatures;
import net.minecraft.world.gen.placementmodifier.BiomePlacementModifier;
import net.minecraft.world.gen.placementmodifier.CountPlacementModifier;
import net.minecraft.world.gen.placementmodifier.HeightRangePlacementModifier;
import net.minecraft.world.gen.placementmodifier.HeightmapPlacementModifier;
import net.minecraft.world.gen.placementmodifier.RandomOffsetPlacementModifier;
import net.minecraft.world.gen.placementmodifier.SquarePlacementModifier;
import net.sevenstars.middleearth.block.registration.NatureBlockRegistryME;
import net.sevenstars.middleearth.features.cooking.CookingBlocks;
import net.sevenstars.middleearth.features.cooking.barley.BarleyBlocks;
import net.sevenstars.middleearth.features.cooking.berry.BerryBlocks;
import net.sevenstars.middleearth.features.cooking.brew.BrewBlocks;
import net.sevenstars.middleearth.features.cooking.caraway.CarawayBlocks;
import net.sevenstars.middleearth.features.cooking.herb.Herb;
import net.sevenstars.middleearth.features.cooking.herb.HerbBlocks;
import net.sevenstars.middleearth.features.cooking.lembas.LembasBlocks;
import net.sevenstars.middleearth.features.cooking.plantation.PlantationBlocks;
import net.sevenstars.middleearth.features.cooking.salt.SaltBlocks;
import net.sevenstars.middleearth.features.farming.stake.StakedCrops;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.configured;
import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.patch;
import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.patchBesideWater;
import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.placed;
import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.rare;

/**
 * The world features of cooking and brewing that CookingWorldgen adds to the biomes: patches of the wild crops, herbs,
 * vines and bushes, and the rock salt veins.
 */
public final class CookingWorldgenFeatures {
    private CookingWorldgenFeatures() {
    }

    /** one plant's patch: tries and spread, then one chunk in rarity gets one; waterReach 0 for any open ground */
    private record Wild(String name, BlockState plant, int tries, int xzSpread, int ySpread, int rarity, int waterReach) {
        Wild(String name, BlockState plant, int tries, int xzSpread, int ySpread, int rarity) {
            this(name, plant, tries, xzSpread, ySpread, rarity, 0);
        }
    }

    private static final int RIPE_AGE = 3;
    private static final int HERB_TRIES = 32, HERB_XZ_SPREAD = 5, HERB_Y_SPREAD = 3, HERB_RARITY = 32;
    // mint wants wet feet: it only takes spots with water up to two blocks off
    private static final int MINT_WATER_REACH = 2, MINT_RARITY = 8;

    private static final int SALT_VEIN_SIZE = 12, SALT_VEINS = 4, SALT_MIN_Y = 20, SALT_MAX_Y = 75;
    // the Sea of Rhûn's shore salt: just under the lake floor
    private static final int SHORE_SALT_VEINS = 3, SHORE_SALT_MIN_DEPTH = -5, SHORE_SALT_MAX_DEPTH = -1;

    private static List<Wild> plants() {
        List<Wild> out = new ArrayList<>(List.of(
                new Wild("patch_wild_red_grapes", ripe(BrewBlocks.RED_GRAPE_BUSH), 48, 6, 3, 32),
                new Wild("patch_wild_white_grapes", ripe(BrewBlocks.WHITE_GRAPE_BUSH), 48, 6, 3, 32),
                new Wild("patch_wild_hops", ripe(StakedCrops.WILD_HOPS), 48, 6, 3, 16),
                new Wild("patch_wild_beans", ripe(StakedCrops.WILD_BEANS), 48, 6, 3, 32),
                new Wild("patch_wild_ginger", CookingBlocks.WILD_GINGER.getDefaultState(), 32, 5, 3, 32),
                new Wild("patch_wild_barley", BarleyBlocks.WILD_BARLEY.getDefaultState(), 32, 5, 3, 12),
                new Wild("patch_wild_lembas_grain", LembasBlocks.WILD_LEMBAS_GRAIN.getDefaultState(), 32, 5, 3, 32),
                new Wild("patch_wild_caraway", CarawayBlocks.WILD_CARAWAY.getDefaultState(), 32, 5, 3, 32),
                new Wild("patch_raspberry_bush", ripe(BerryBlocks.RASPBERRY_BUSH), 24, 5, 3, 48),
                new Wild("patch_blackberry_bush", ripe(BerryBlocks.BLACKBERRY_BUSH), 24, 5, 3, 40),
                new Wild("patch_blueberry_bush", ripe(BerryBlocks.BLUEBERRY_BUSH), 32, 5, 3, 32),
                new Wild("patch_meadow_white_mushroom", NatureBlockRegistryME.WHITE_MUSHROOM.getDefaultState(), 24, 5, 3, 40),
                new Wild("patch_tea_bush", ripe(PlantationBlocks.TEA_BUSH), 32, 5, 3, 24),
                new Wild("patch_coffee_bush", ripe(PlantationBlocks.COFFEE_BUSH), 32, 5, 3, 24)));
        for (Map.Entry<Herb, Block> herb : HerbBlocks.WILD.entrySet()) {
            boolean mint = herb.getKey() == Herb.MINT;
            out.add(new Wild("patch_wild_" + herb.getKey().id, herb.getValue().getDefaultState(), HERB_TRIES, HERB_XZ_SPREAD, HERB_Y_SPREAD,
                    mint ? MINT_RARITY : HERB_RARITY, mint ? MINT_WATER_REACH : 0));
        }
        return out;
    }

    // bushes and vines grow wild already fruiting
    private static BlockState ripe(Block bush) {
        return bush.getDefaultState().with(Properties.AGE_3, RIPE_AGE);
    }

    public static void bootstrapConfigured(Registerable<ConfiguredFeature<?, ?>> context) {
        for (Wild w : plants()) {
            ConfiguredFeatures.register(context, configured(w.name()), Feature.RANDOM_PATCH, w.waterReach() > 0
                    ? patchBesideWater(w.plant(), w.tries(), w.xzSpread(), w.ySpread(), w.waterReach())
                    : patch(w.plant(), w.tries(), w.xzSpread(), w.ySpread()));
        }
        ConfiguredFeatures.register(context, configured("ore_white_rock_salt"), Feature.ORE, saltVein(SaltBlocks.WHITE_ROCK_SALT));
        ConfiguredFeatures.register(context, configured("ore_pink_rock_salt"), Feature.ORE, saltVein(SaltBlocks.PINK_ROCK_SALT));
    }

    // rock salt replaces stone and the desert and shore ground above it
    private static OreFeatureConfig saltVein(Block salt) {
        BlockState state = salt.getDefaultState();
        List<OreFeatureConfig.Target> targets = new ArrayList<>();
        targets.add(OreFeatureConfig.createTarget(new TagMatchRuleTest(BlockTags.BASE_STONE_OVERWORLD), state));
        for (Block ground : List.of(Blocks.SAND, Blocks.RED_SAND, Blocks.SANDSTONE, Blocks.RED_SANDSTONE, Blocks.GRAVEL)) {
            targets.add(OreFeatureConfig.createTarget(new BlockMatchRuleTest(ground), state));
        }
        return new OreFeatureConfig(targets, SALT_VEIN_SIZE, 0.0F);
    }

    public static void bootstrapPlaced(Registerable<PlacedFeature> context) {
        RegistryEntryLookup<ConfiguredFeature<?, ?>> features = context.getRegistryLookup(RegistryKeys.CONFIGURED_FEATURE);
        for (Wild w : plants()) {
            PlacedFeatures.register(context, placed(w.name()), features.getOrThrow(configured(w.name())), rare(w.rarity(), Heightmap.Type.MOTION_BLOCKING));
        }
        for (String salt : List.of("ore_white_rock_salt", "ore_pink_rock_salt")) {
            PlacedFeatures.register(context, placed(salt), features.getOrThrow(configured(salt)), CountPlacementModifier.of(SALT_VEINS),
                    SquarePlacementModifier.of(), HeightRangePlacementModifier.uniform(YOffset.fixed(SALT_MIN_Y), YOffset.fixed(SALT_MAX_Y)));
        }
        PlacedFeatures.register(context, placed("ore_shore_pink_rock_salt"), features.getOrThrow(configured("ore_pink_rock_salt")),
                CountPlacementModifier.of(SHORE_SALT_VEINS), SquarePlacementModifier.of(), HeightmapPlacementModifier.of(Heightmap.Type.OCEAN_FLOOR_WG),
                RandomOffsetPlacementModifier.of(ConstantIntProvider.create(0), UniformIntProvider.create(SHORE_SALT_MIN_DEPTH, SHORE_SALT_MAX_DEPTH)),
                BiomePlacementModifier.of());
    }
}

package net.sevenstars.middleearth.features.dishes.datagen;

import net.minecraft.registry.Registerable;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.world.Heightmap;
import net.minecraft.world.gen.feature.ConfiguredFeature;
import net.minecraft.world.gen.feature.ConfiguredFeatures;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.PlacedFeature;
import net.minecraft.world.gen.feature.PlacedFeatures;
import net.sevenstars.middleearth.features.dishes.DishIngredients;

import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.configured;
import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.patch;
import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.placed;
import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.rare;

/** The wild oat patch that DishIngredients adds to the has_wild_oats biomes. */
public final class DishWorldgenFeatures {
    private DishWorldgenFeatures() {
    }

    private static final String WILD_OATS = "patch_wild_oats";
    private static final int TRIES = 32, XZ_SPREAD = 5, Y_SPREAD = 3, RARITY = 32;

    public static void bootstrapConfigured(Registerable<ConfiguredFeature<?, ?>> context) {
        ConfiguredFeatures.register(context, configured(WILD_OATS), Feature.RANDOM_PATCH,
                patch(DishIngredients.WILD_OATS.getDefaultState(), TRIES, XZ_SPREAD, Y_SPREAD));
    }

    public static void bootstrapPlaced(Registerable<PlacedFeature> context) {
        PlacedFeatures.register(context, placed(WILD_OATS), context.getRegistryLookup(RegistryKeys.CONFIGURED_FEATURE).getOrThrow(configured(WILD_OATS)),
                rare(RARITY, Heightmap.Type.MOTION_BLOCKING));
    }
}

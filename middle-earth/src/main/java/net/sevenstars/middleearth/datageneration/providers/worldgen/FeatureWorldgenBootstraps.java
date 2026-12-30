package net.sevenstars.middleearth.datageneration.providers.worldgen;

import net.minecraft.registry.Registerable;
import net.minecraft.world.gen.feature.ConfiguredFeature;
import net.minecraft.world.gen.feature.PlacedFeature;
import net.sevenstars.middleearth.features.barrows.datagen.BarrowWorldgenFeatures;
import net.sevenstars.middleearth.features.cooking.datagen.CookingWorldgenFeatures;
import net.sevenstars.middleearth.features.crystals.datagen.CrystalWorldgenFeatures;
import net.sevenstars.middleearth.features.dishes.datagen.DishWorldgenFeatures;
import net.sevenstars.middleearth.features.drinks.datagen.DrinkWorldgenFeatures;
import net.sevenstars.middleearth.features.dunes.datagen.DuneWorldgenFeatures;
import net.sevenstars.middleearth.features.generation.caves.datagen.CaveWorldgenFeatures;
import net.sevenstars.middleearth.features.khand.datagen.KhandWorldgenFeatures;
import net.sevenstars.middleearth.features.wildlife.datagen.EastWorldgenFeatures;

/**
 * The configured and placed features that feature packages own, gathered for the registry builder. Each feature adds its
 * own to the biomes at load, by key, so the biome files and their feature order are untouched.
 */
public final class FeatureWorldgenBootstraps {
    private FeatureWorldgenBootstraps() {
    }

    public static void configured(Registerable<ConfiguredFeature<?, ?>> context) {
        BarrowWorldgenFeatures.bootstrapConfigured(context);
        CaveWorldgenFeatures.bootstrapConfigured(context);
        CookingWorldgenFeatures.bootstrapConfigured(context);
        CrystalWorldgenFeatures.bootstrapConfigured(context);
        DishWorldgenFeatures.bootstrapConfigured(context);
        DrinkWorldgenFeatures.bootstrapConfigured(context);
        DuneWorldgenFeatures.bootstrapConfigured(context);
        EastWorldgenFeatures.bootstrapConfigured(context);
        KhandWorldgenFeatures.bootstrapConfigured(context);
    }

    public static void placed(Registerable<PlacedFeature> context) {
        BarrowWorldgenFeatures.bootstrapPlaced(context);
        CaveWorldgenFeatures.bootstrapPlaced(context);
        CookingWorldgenFeatures.bootstrapPlaced(context);
        CrystalWorldgenFeatures.bootstrapPlaced(context);
        DishWorldgenFeatures.bootstrapPlaced(context);
        DrinkWorldgenFeatures.bootstrapPlaced(context);
        DuneWorldgenFeatures.bootstrapPlaced(context);
        EastWorldgenFeatures.bootstrapPlaced(context);
        KhandWorldgenFeatures.bootstrapPlaced(context);
    }
}

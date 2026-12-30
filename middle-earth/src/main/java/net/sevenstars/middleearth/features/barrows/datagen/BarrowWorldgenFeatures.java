package net.sevenstars.middleearth.features.barrows.datagen;

import net.minecraft.registry.Registerable;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.world.Heightmap;
import net.minecraft.world.gen.feature.ConfiguredFeature;
import net.minecraft.world.gen.feature.ConfiguredFeatures;
import net.minecraft.world.gen.feature.PlacedFeature;
import net.minecraft.world.gen.feature.PlacedFeatures;
import net.sevenstars.middleearth.features.barrows.Barrows;

import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.configured;
import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.counted;
import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.placed;

/** The standing stones of the Barrow-downs. */
public final class BarrowWorldgenFeatures {
    private BarrowWorldgenFeatures() {
    }

    private static final String STONES = "barrow_stones";
    private static final int TRIES_PER_CHUNK = 2;

    public static void bootstrapConfigured(Registerable<ConfiguredFeature<?, ?>> context) {
        ConfiguredFeatures.register(context, configured(STONES), Barrows.STONES);
    }

    public static void bootstrapPlaced(Registerable<PlacedFeature> context) {
        PlacedFeatures.register(context, placed(STONES), context.getRegistryLookup(RegistryKeys.CONFIGURED_FEATURE).getOrThrow(configured(STONES)),
                counted(TRIES_PER_CHUNK, Heightmap.Type.WORLD_SURFACE_WG));
    }
}

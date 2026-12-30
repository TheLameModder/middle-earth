package net.sevenstars.middleearth.features.dunes.datagen;

import net.minecraft.registry.Registerable;
import net.minecraft.registry.RegistryEntryLookup;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.world.Heightmap;
import net.minecraft.world.gen.feature.ConfiguredFeature;
import net.minecraft.world.gen.feature.ConfiguredFeatures;
import net.minecraft.world.gen.feature.PlacedFeature;
import net.minecraft.world.gen.feature.PlacedFeatures;
import net.sevenstars.middleearth.features.dunes.Dunes;

import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.configured;
import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.placed;
import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.rare;

/** The Harad desert's rock spires and lost travellers, the travellers a little more common in the stone badlands. */
public final class DuneWorldgenFeatures {
    private DuneWorldgenFeatures() {
    }

    private static final int SPIRE_RARITY = 60, REMAINS_RARITY = 50, BADLANDS_REMAINS_RARITY = 30;

    public static void bootstrapConfigured(Registerable<ConfiguredFeature<?, ?>> context) {
        ConfiguredFeatures.register(context, configured("dune_spire"), Dunes.DUNE_SPIRE);
        ConfiguredFeatures.register(context, configured("desert_remains"), Dunes.DESERT_REMAINS);
    }

    public static void bootstrapPlaced(Registerable<PlacedFeature> context) {
        RegistryEntryLookup<ConfiguredFeature<?, ?>> features = context.getRegistryLookup(RegistryKeys.CONFIGURED_FEATURE);
        PlacedFeatures.register(context, placed("dune_spire"), features.getOrThrow(configured("dune_spire")),
                rare(SPIRE_RARITY, Heightmap.Type.OCEAN_FLOOR_WG));
        PlacedFeatures.register(context, placed("desert_remains"), features.getOrThrow(configured("desert_remains")),
                rare(REMAINS_RARITY, Heightmap.Type.OCEAN_FLOOR_WG));
        PlacedFeatures.register(context, placed("desert_remains_badlands"), features.getOrThrow(configured("desert_remains")),
                rare(BADLANDS_REMAINS_RARITY, Heightmap.Type.OCEAN_FLOOR_WG));
    }
}

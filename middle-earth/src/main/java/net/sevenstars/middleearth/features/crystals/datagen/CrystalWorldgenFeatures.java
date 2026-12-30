package net.sevenstars.middleearth.features.crystals.datagen;

import net.minecraft.registry.Registerable;
import net.minecraft.registry.RegistryEntryLookup;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.world.gen.YOffset;
import net.minecraft.world.gen.feature.ConfiguredFeature;
import net.minecraft.world.gen.feature.ConfiguredFeatures;
import net.minecraft.world.gen.feature.PlacedFeature;
import net.minecraft.world.gen.feature.PlacedFeatures;
import net.minecraft.world.gen.placementmodifier.BiomePlacementModifier;
import net.minecraft.world.gen.placementmodifier.CountPlacementModifier;
import net.minecraft.world.gen.placementmodifier.HeightRangePlacementModifier;
import net.minecraft.world.gen.placementmodifier.RarityFilterPlacementModifier;
import net.minecraft.world.gen.placementmodifier.SquarePlacementModifier;
import net.sevenstars.middleearth.features.crystals.LuminousCrystals;

import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.configured;
import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.placed;

/** Luminous crystal outcrops: thick in the Izheraban caves, rare small grottos in the deep dark. */
public final class CrystalWorldgenFeatures {
    private CrystalWorldgenFeatures() {
    }

    private static final String OUTCROP = "luminous_outcrop";
    private static final int FLOOR_CLEARANCE = 8, CAVE_ROOF_CLEARANCE = 32, CAVE_TRIES = 8;
    private static final int DEEP_RARITY = 6, DEEP_TRIES = 10, DEEP_TOP_Y = -100;

    public static void bootstrapConfigured(Registerable<ConfiguredFeature<?, ?>> context) {
        ConfiguredFeatures.register(context, configured(OUTCROP), LuminousCrystals.OUTCROP);
    }

    public static void bootstrapPlaced(Registerable<PlacedFeature> context) {
        RegistryEntryLookup<ConfiguredFeature<?, ?>> features = context.getRegistryLookup(RegistryKeys.CONFIGURED_FEATURE);
        PlacedFeatures.register(context, placed(OUTCROP), features.getOrThrow(configured(OUTCROP)),
                CountPlacementModifier.of(CAVE_TRIES), SquarePlacementModifier.of(),
                HeightRangePlacementModifier.uniform(YOffset.aboveBottom(FLOOR_CLEARANCE), YOffset.belowTop(CAVE_ROOF_CLEARANCE)),
                BiomePlacementModifier.of());
        PlacedFeatures.register(context, placed(OUTCROP + "_deep"), features.getOrThrow(configured(OUTCROP)),
                RarityFilterPlacementModifier.of(DEEP_RARITY), CountPlacementModifier.of(DEEP_TRIES), SquarePlacementModifier.of(),
                HeightRangePlacementModifier.uniform(YOffset.aboveBottom(FLOOR_CLEARANCE), YOffset.fixed(DEEP_TOP_Y)),
                BiomePlacementModifier.of());
    }
}

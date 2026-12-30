package net.sevenstars.middleearth.features.generation.caves.datagen;

import net.minecraft.registry.Registerable;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.world.gen.feature.ConfiguredFeature;
import net.minecraft.world.gen.feature.ConfiguredFeatures;
import net.minecraft.world.gen.feature.PlacedFeature;
import net.minecraft.world.gen.feature.PlacedFeatures;
import net.sevenstars.middleearth.features.generation.caves.Caves;

import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.configured;
import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.placed;

/** The pass that turns mithril ore a mine left beside air back into stone; it works over the whole chunk, so it takes no placement. */
public final class CaveWorldgenFeatures {
    private CaveWorldgenFeatures() {
    }

    private static final String MITHRIL = "misty_mine_mithril";

    public static void bootstrapConfigured(Registerable<ConfiguredFeature<?, ?>> context) {
        ConfiguredFeatures.register(context, configured(MITHRIL), Caves.MISTY_MINE_MITHRIL);
    }

    public static void bootstrapPlaced(Registerable<PlacedFeature> context) {
        PlacedFeatures.register(context, placed(MITHRIL), context.getRegistryLookup(RegistryKeys.CONFIGURED_FEATURE).getOrThrow(configured(MITHRIL)));
    }
}

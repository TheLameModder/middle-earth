package net.sevenstars.middleearth.features.drinks.datagen;

import net.minecraft.block.BlockState;
import net.minecraft.registry.Registerable;
import net.minecraft.registry.RegistryEntryLookup;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.state.property.Properties;
import net.minecraft.world.Heightmap;
import net.minecraft.world.gen.feature.ConfiguredFeature;
import net.minecraft.world.gen.feature.ConfiguredFeatures;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.PlacedFeature;
import net.minecraft.world.gen.feature.PlacedFeatures;
import net.sevenstars.middleearth.features.drinks.DrinkIngredients;

import java.util.List;

import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.configured;
import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.patch;
import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.placed;
import static net.sevenstars.middleearth.features.generation.worldfeatures.WorldgenData.rare;

/** The wild millet, cardamom and elder patches that DrinkIngredients adds to the biomes. */
public final class DrinkWorldgenFeatures {
    private DrinkWorldgenFeatures() {
    }

    /** one plant's patch: tries a patch, then one chunk in rarity gets one */
    private record Wild(String name, BlockState plant, int tries, int rarity) {
    }

    private static final int RIPE_AGE = 3, XZ_SPREAD = 5, Y_SPREAD = 3;

    private static List<Wild> plants() {
        return List.of(
                new Wild("patch_wild_millet", DrinkIngredients.WILD_MILLET.getDefaultState(), 32, 32),
                new Wild("patch_wild_cardamom", DrinkIngredients.WILD_CARDAMOM.getDefaultState(), 32, 32),
                // the elder grows wild already fruiting
                new Wild("patch_elder_bush", DrinkIngredients.ELDER_BUSH.getDefaultState().with(Properties.AGE_3, RIPE_AGE), 24, 40));
    }

    public static void bootstrapConfigured(Registerable<ConfiguredFeature<?, ?>> context) {
        for (Wild w : plants()) {
            ConfiguredFeatures.register(context, configured(w.name()), Feature.RANDOM_PATCH, patch(w.plant(), w.tries(), XZ_SPREAD, Y_SPREAD));
        }
    }

    public static void bootstrapPlaced(Registerable<PlacedFeature> context) {
        RegistryEntryLookup<ConfiguredFeature<?, ?>> features = context.getRegistryLookup(RegistryKeys.CONFIGURED_FEATURE);
        for (Wild w : plants()) {
            PlacedFeatures.register(context, placed(w.name()), features.getOrThrow(configured(w.name())), rare(w.rarity(), Heightmap.Type.MOTION_BLOCKING));
        }
    }
}

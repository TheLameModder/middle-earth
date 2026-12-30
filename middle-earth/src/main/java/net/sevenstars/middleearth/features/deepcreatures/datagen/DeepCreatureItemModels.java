package net.sevenstars.middleearth.features.deepcreatures.datagen;

import net.sevenstars.middleearth.datageneration.providers.models.ItemModelKit;
import net.sevenstars.middleearth.features.deepcreatures.DeepCreatures;

/**
 * Datagen: the item icons of the deep creatures: their spawn eggs and the blind cave fish.
 */
public final class DeepCreatureItemModels {
    private DeepCreatureItemModels() {
    }

    public static void generate(ItemModelKit kit) {
        deepCreatures(kit);
        spawnEggs(kit);
    }

    // The deep creatures items, each a flat icon.
    private static void deepCreatures(ItemModelKit kit) {
        kit.flat(DeepCreatures.BLIND_CAVE_FISH_BUCKET);
        kit.flat(DeepCreatures.COOKED_BLIND_CAVE_FISH);
    }

    // Every deep creature spawn egg.
    private static void spawnEggs(ItemModelKit kit) {
        DeepCreatures.SPAWN_EGGS.forEach(kit::flat);
    }
}

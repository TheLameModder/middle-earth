package net.sevenstars.middleearth.features.crystals.datagen;

import net.sevenstars.middleearth.datageneration.providers.models.ItemModelKit;
import net.sevenstars.middleearth.features.crystals.LuminousBlocks;

/**
 * Datagen: the item icon of the luminous shard.
 */
public final class CrystalItemModels {
    private CrystalItemModels() {
    }

    public static void generate(ItemModelKit kit) {
        luminous(kit);
    }

    // The luminous items, each a flat icon.
    private static void luminous(ItemModelKit kit) {
        kit.flat(LuminousBlocks.LUMINOUS_SHARD);
    }
}

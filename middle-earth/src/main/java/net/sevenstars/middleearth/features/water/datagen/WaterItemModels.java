package net.sevenstars.middleearth.features.water.datagen;

import net.sevenstars.middleearth.datageneration.providers.models.ItemModelKit;

/**
 * Datagen: the flat icon of the ice pan, whose definition its block model writes.
 */
public final class WaterItemModels {
    private WaterItemModels() {
    }

    public static void generate(ItemModelKit kit) {
        kit.model("ice_pan");
    }
}

package net.sevenstars.middleearth.features.smithing.datagen;

import net.sevenstars.middleearth.datageneration.providers.models.ItemModelKit;

/**
 * Datagen: smithing item models that belong to no item of their own: shapes that hand-made definitions and
 * renderers name.
 */
public final class SmithingItemModels {
    private SmithingItemModels() {
    }

    public static void generate(ItemModelKit kit) {
        kit.model("crucible_tongs");
    }
}

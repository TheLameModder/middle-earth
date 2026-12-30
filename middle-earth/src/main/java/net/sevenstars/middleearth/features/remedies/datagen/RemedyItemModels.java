package net.sevenstars.middleearth.features.remedies.datagen;

import net.sevenstars.middleearth.datageneration.providers.models.ItemModelKit;
import net.sevenstars.middleearth.features.remedies.Remedies;

/**
 * Datagen: the item icons of the remedies.
 */
public final class RemedyItemModels {
    private RemedyItemModels() {
    }

    public static void generate(ItemModelKit kit) {
        remedies(kit);
    }

    // The remedies items, each a flat icon.
    private static void remedies(ItemModelKit kit) {
        kit.flat(Remedies.SALVE);
        kit.flat(Remedies.HERB_PASTE);
        kit.flat(Remedies.POULTICE);
    }
}

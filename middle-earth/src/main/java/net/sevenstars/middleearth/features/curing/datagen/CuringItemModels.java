package net.sevenstars.middleearth.features.curing.datagen;

import net.sevenstars.middleearth.datageneration.providers.models.ItemModelKit;
import net.sevenstars.middleearth.features.curing.CuringItems;

/**
 * Datagen: the item icons of cured meat and fish, and the raw and salted models the drying rack and the
 * salted-meat definitions switch between.
 */
public final class CuringItemModels {
    private CuringItemModels() {
    }

    public static void generate(ItemModelKit kit) {
        curing(kit);
        models(kit);
    }

    // The curing items, each a flat icon.
    private static void curing(ItemModelKit kit) {
        kit.flat(CuringItems.DRIED_CRAB_CLAW);
        kit.flat(CuringItems.DRIED_POULTRY_LEG);
        kit.flat(CuringItems.POULTRY_JERKY);
        kit.flat(CuringItems.SALT_PORK);
        kit.flat(CuringItems.SMOKED_PORK);
    }

    // Models with no item of their own, used by hand-made definitions or renderers.
    private static void models(ItemModelKit kit) {
        kit.model("blind_cave_fish");
        kit.model("carp");
        kit.model("perch");
        kit.model("pike");
        kit.model("raw_bacon");
        kit.model("raw_crab");
        kit.model("raw_crab_claw");
        kit.model("raw_poultry_leg");
        kit.model("raw_poultry_nibbles");
        kit.model("salted/beef");
        kit.model("salted/blind_cave_fish");
        kit.model("salted/carp");
        kit.model("salted/cod");
        kit.model("salted/mutton");
        kit.model("salted/perch");
        kit.model("salted/pike");
        kit.model("salted/porkchop");
        kit.model("salted/rabbit");
        kit.model("salted/raw_bacon");
        kit.model("salted/raw_crab");
        kit.model("salted/raw_crab_claw");
        kit.model("salted/raw_poultry_leg");
        kit.model("salted/raw_poultry_nibbles");
        kit.model("salted/salmon");
        kit.model("salted/sturgeon");
        kit.model("sturgeon");
    }
}

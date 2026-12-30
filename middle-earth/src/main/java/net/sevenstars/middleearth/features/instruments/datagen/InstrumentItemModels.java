package net.sevenstars.middleearth.features.instruments.datagen;

import net.sevenstars.middleearth.datageneration.providers.models.ItemModelKit;

import static net.sevenstars.middleearth.datageneration.providers.models.ItemModelKit.item;

/**
 * Datagen: the flat inventory icons of the instruments; held, they show their own shapes.
 */
public final class InstrumentItemModels {
    private InstrumentItemModels() {
    }

    public static void generate(ItemModelKit kit) {
        models(kit);
    }

    // Models with no item of their own, used by hand-made definitions or renderers.
    private static void models(ItemModelKit kit) {
        kit.model("dwarven_drum_inventory", item("dwarven_drum"));
        kit.model("elven_flute_inventory", item("elven_flute"));
        kit.model("elven_harp_inventory", item("elven_harp"));
        kit.model("signal_horn_inventory", item("signal_horn"));
    }
}

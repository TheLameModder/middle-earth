package net.sevenstars.middleearth.datageneration.content.models;

import net.sevenstars.middleearth.datageneration.providers.models.ItemModelKit;

import static net.sevenstars.middleearth.datageneration.providers.models.ItemModelKit.block;
import static net.sevenstars.middleearth.datageneration.providers.models.ItemModelKit.item;
import static net.sevenstars.middleearth.datageneration.providers.models.ItemModelKit.vanillaItem;

/**
 * Datagen: item models for decorative blocks and items: the standing mirror and structure marker icons, the
 * worn statue icons, and the flat icons of the lamps and lanterns shown in a shade.
 */
public final class DecorativeItemModels {
    private DecorativeItemModels() {
    }

    public static void generate(ItemModelKit kit) {
        decorative(kit);
        models(kit);
    }

    // Flat icons whose definitions the block models write.
    private static void decorative(ItemModelKit kit) {
        kit.model("standing_mirror");
        kit.model("structure_marker", block("structure_nest_disabled"));
    }

    // Models with no item of their own, used by hand-made definitions or renderers.
    private static void models(ItemModelKit kit) {
        kit.model("basalt_statue_broken");
        kit.model("basalt_statue_cracked");
        kit.model("basalt_statue_ruined");
        kit.model("calcite_statue_broken");
        kit.model("calcite_statue_cracked");
        kit.model("calcite_statue_ruined");
        kit.model("candlestick");
        kit.model("ceramic_lamp");
        kit.model("deepslate_statue_broken");
        kit.model("deepslate_statue_cracked");
        kit.model("deepslate_statue_ruined");
        kit.model("diorite_statue_broken");
        kit.model("diorite_statue_cracked");
        kit.model("diorite_statue_ruined");
        kit.model("gabbro_statue_broken");
        kit.model("gabbro_statue_cracked");
        kit.model("gabbro_statue_ruined");
        kit.model("galonn_statue_broken");
        kit.model("galonn_statue_cracked");
        kit.model("galonn_statue_ruined");
        kit.model("khagalaban_statue_broken");
        kit.model("khagalaban_statue_cracked");
        kit.model("khagalaban_statue_ruined");
        kit.model("noldorin_statue");
        kit.model("noldorin_statue_broken");
        kit.model("noldorin_statue_cracked");
        kit.model("noldorin_statue_ruined");
        kit.model("pumice_statue_broken");
        kit.model("pumice_statue_cracked");
        kit.model("pumice_statue_ruined");
        kit.model("tuff_statue_broken");
        kit.model("tuff_statue_cracked");
        kit.model("tuff_statue_ruined");
        kit.model("zigilaban_statue_broken");
        kit.model("zigilaban_statue_cracked");
        kit.model("zigilaban_statue_ruined");
        kit.model("citrine_bullseye_lamp_flat", item("citrine_bullseye_lamp"));
        kit.model("held/shaded_ceramic_lamp_flat", item("held/shaded_ceramic_lamp"));
        kit.model("held/shaded_crude_lantern_flat", item("held/shaded_crude_lantern"));
        kit.model("held/shaded_crystal_lamp_flat", item("held/shaded_crystal_lamp"));
        kit.model("held/shaded_dwarven_lantern_flat", item("held/shaded_dwarven_lantern"));
        kit.model("held/shaded_elven_lantern_flat", item("held/shaded_elven_lantern"));
        kit.model("held/shaded_lantern_flat", item("held/shaded_lantern"));
        kit.model("held/shaded_lead_lantern_flat", item("held/shaded_lead_lantern"));
        kit.model("held/shaded_silver_lantern_flat", item("held/shaded_silver_lantern"));
        kit.model("held/shaded_soul_lantern_flat", vanillaItem("soul_lantern"));
        kit.model("held/shaded_treated_steel_lantern_flat", item("held/shaded_treated_steel_lantern"));
        kit.model("mirdain_beam_lamp_flat", item("mirdain_beam_lamp"));
    }
}

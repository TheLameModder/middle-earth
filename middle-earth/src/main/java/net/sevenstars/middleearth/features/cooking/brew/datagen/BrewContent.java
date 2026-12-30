package net.sevenstars.middleearth.features.cooking.brew.datagen;

import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.registry.Registerable;

import net.sevenstars.middleearth.features.cooking.brew.Brew;
import net.sevenstars.middleearth.features.cooking.brew.BrewEffects;
import net.sevenstars.middleearth.features.cooking.brew.Dorwinion;
import net.sevenstars.middleearth.features.cooking.cheese.datagen.CheeseBrewContent;
import net.sevenstars.middleearth.features.deepcreatures.DeepCreatures;
import net.sevenstars.middleearth.features.drinks.Drinks;
import net.sevenstars.middleearth.features.entjars.EntJars;
import net.sevenstars.middleearth.statusEffects.StatusEffectRegistryME;

import static net.sevenstars.middleearth.features.cooking.brew.datagen.BrewSpec.brew;

/**
 * Datagen: every brew the pot boils and the keg ages. Each gives only what differs from a plain brew (strength 1,
 * half a day to ferment, no effects); colours are the drink as it shows in the vessel. The cheeses are brews too,
 * and are kept with the cheese.
 */
public final class BrewContent {
    private BrewContent() {
    }

    public static void bootstrap(Registerable<Brew> context) {
        ales(context);
        wines(context);
        ciders(context);
        meads(context);
        spirits(context);
        juices(context);
        teas(context);
        warmers(context);
        plain(context);
        CheeseBrewContent.bootstrap(context);
    }

    // Ales, beers and stouts, from malt and hops; the orc draught too.
    private static void ales(Registerable<Brew> context) {
        brew(context, "ale", 0xC98A2E).food(2, 0.4F).frothy().register();
        brew(context, "bree_beer", 0x8A5226).strength(2).ferment(14000).food(2, 0.5F).frothy().foam(0xF0E2C4)
            .register();
        brew(context, "fireweed_ale", 0xB87333).strength(2).ferment(13000).food(3, 0.6F)
            .effect(StatusEffects.FIRE_RESISTANCE, 200).frothy().foam(0xF5DBE5).aging(3.0F).register();
        brew(context, "millet_beer", 0xD8C07A).food(2, 0.4F).frothy().register();
        brew(context, "orc_draught", 0x4A5A1E).strength(3).ferment(8000).food(2, 0.2F)
            .effect(StatusEffects.STRENGTH, 200).effect(Drinks.HEARTY, 200, 1).effect(BrewEffects.CHURNING_GUT, 200)
            .harm(3.0F).register();
        brew(context, "porter", 0x3A2418).strength(2).food(3, 0.6F).frothy().foam(0xC9B48C).register();
        brew(context, "rohan_ale", 0xA0521C).strength(3).ferment(16000).food(2, 0.5F).frothy().foam(0xEAD8B0)
            .register();
        brew(context, "shire_ale", 0xD9A030).food(3, 0.6F).frothy().register();
        brew(context, "small_beer", 0xC8A45A).strength(0).ferment(8000).food(3, 0.6F).frothy().register();
        brew(context, "stout", 0x3B2416).strength(2).ferment(16000).food(3, 0.6F).frothy().foam(0xBAA092).register();
    }

    // Wines, the Dorwinion vintages among them.
    private static void wines(Registerable<Brew> context) {
        brew(context, "blackberry_wine", 0x3C1648).strength(2).ferment(16000).food(1, 0.4F).register();
        brew(context, "blueberry_wine", 0x34406E).strength(2).ferment(16000).food(1, 0.4F).register();
        brew(context, "date_wine", 0x9A4A24).strength(2).ferment(24000).food(3, 0.4F).register();
        brew(context, "dorwinion_sparkling_wine", 0xE8D27A).strength(3).ferment(36000).food(1, 0.4F).register();
        brew(context, "dorwinion_spiced_wine", 0x700022).strength(3).food(1, 0.4F).hot().register();
        brew(context, "dorwinion_style_sparkling_wine", 0xEEDC92).strength(2).ferment(36000).food(1, 0.4F).register();
        brew(context, "dorwinion_vintage", 0x6B1038).strength(4).ferment(36000).food(1, 0.4F).register();
        brew(context, "dorwinion_wine", 0x8A1E5A).strength(3).ferment(36000).food(1, 0.4F).register();
        brew(context, "mulled_wine", 0x7A1F2B).strength(2).food(2, 0.4F).effect(Drinks.HEARTY, 800).hot().register();
        brew(context, "myrtle_wine", 0x4A1E3A).strength(2).ferment(8000).food(2, 0.4F).register();
        brew(context, "raspberry_wine", 0xA8203A).strength(2).ferment(16000).food(1, 0.4F).register();
        brew(context, "red_wine", 0x6E1A2A).strength(2).ferment(24000).food(1, 0.3F).register();
        brew(context, "rose_hip_wine", 0xB02E26).strength(2).ferment(16000).food(1, 0.4F).register();
        brew(context, "rowan_wine", 0xC8501E).strength(2).ferment(16000).food(1, 0.4F).register();
        brew(context, "white_wine", 0xE6D98A).strength(2).ferment(24000).food(1, 0.3F).register();
    }

    // Ciders and perry.
    private static void ciders(Registerable<Brew> context) {
        brew(context, "blackberry_cider", 0x8A3A5C).food(2, 0.4F).register();
        brew(context, "blueberry_cider", 0x6A5A9A).food(2, 0.4F).register();
        brew(context, "cherry_cider", 0xB8384A).food(2, 0.4F).register();
        brew(context, "cider", 0xD9B54A).food(2, 0.4F).register();
        brew(context, "hot_cider", 0xC98A2E).food(2, 0.5F).effect(StatusEffects.SPEED, 300).hot().register();
        brew(context, "perry", 0xD8D27A).food(2, 0.4F).register();
        brew(context, "plum_cider", 0x9A4A6A).food(2, 0.4F).register();
        brew(context, "raspberry_cider", 0xD9647A).food(2, 0.4F).register();
        brew(context, "strawberry_cider", 0xE07A70).food(2, 0.4F).register();
    }

    // Meads, from honey.
    private static void meads(Registerable<Brew> context) {
        brew(context, "athelas_mead", 0xC8B860).strength(2).food(3, 0.6F).effect(StatusEffects.REGENERATION, 200).hot()
            .register();
        brew(context, "beorns_mead", 0xDBBA4C).strength(2).ferment(16000).food(3, 0.6F)
            .effect(StatusEffects.ABSORPTION, 600).aging(2.0F).register();
        brew(context, "juniper_mead", 0xC9B860).strength(2).ferment(8000).food(2, 0.5F).effect(Drinks.HEARTY, 600)
            .aging(4.0F).register();
        brew(context, "mead", 0xE0B040).strength(2).ferment(16000).food(2, 0.5F).register();
        brew(context, "spiced_mead", 0xD9962E).strength(2).food(3, 0.6F).effect(StatusEffects.REGENERATION, 100).hot()
            .register();
    }

    // Spirits and brandies, the strongest brews, slow to ferment.
    private static void spirits(Registerable<Brew> context) {
        brew(context, "apple_brandy", 0xD9B84A).strength(4).ferment(48000).food(1, 0.1F).register();
        brew(context, "cane_rum", 0x8A4B14).strength(4).ferment(48000).food(1, 0.1F).register();
        brew(context, "caraway_spirit", 0xEDE3B0).strength(4).ferment(48000).food(1, 0.1F).effect(Drinks.WARMED, 1200)
            .drunkYoung().register();
        brew(context, "cherry_brandy", 0x8E1F24).strength(4).ferment(48000).food(1, 0.1F).register();
        brew(context, "date_spirit", 0xD8A55A).strength(4).ferment(48000).food(1, 0.1F).register();
        brew(context, "grape_brandy", 0xB8860B).strength(4).ferment(48000).food(1, 0.1F).register();
        brew(context, "malt_whisky", 0xC27A1E).strength(4).ferment(48000).food(1, 0.1F).effect(Drinks.WARMED, 1200)
            .aging(3.0F).register();
        brew(context, "millet_spirit", 0xEEF2EE).strength(4).ferment(48000).food(1, 0.1F).drunkYoung().register();
        brew(context, "pear_brandy", 0xE3D27A).strength(4).ferment(48000).food(1, 0.1F).register();
        brew(context, "plum_brandy", 0xB5799A).strength(4).ferment(48000).food(1, 0.1F).register();
        brew(context, "potato_spirit", 0xE8F0F2).strength(4).ferment(48000).food(1, 0.1F).drunkYoung().register();
    }

    // Fruit juices, served straight from the pot and never kegged.
    private static void juices(Registerable<Brew> context) {
        brew(context, "apple_juice", 0xE8C060).strength(0).food(2, 0.4F).hot().register();
        brew(context, "blackberry_juice", 0x5A2A6A).strength(0).food(2, 0.4F).hot().register();
        brew(context, "blueberry_juice", 0x5A6EA4).strength(0).food(2, 0.4F).hot().register();
        brew(context, "mulberry_juice", 0x5A1E4A).strength(0).food(2, 0.4F).hot().register();
        brew(context, "raspberry_juice", 0xD8405E).strength(0).food(2, 0.4F).hot().register();
        brew(context, "red_grape_juice", 0x7A2448).strength(0).food(2, 0.4F).hot().register();
        brew(context, "sea_buckthorn_juice", 0xF0922E).strength(0).food(2, 0.4F).hot().register();
        brew(context, "strawberry_juice", 0xE04A50).strength(0).food(2, 0.4F).hot().register();
        brew(context, "white_grape_juice", 0xE0D890).strength(0).food(2, 0.4F).hot().register();
    }

    // Teas, served hot from the pot.
    private static void teas(Registerable<Brew> context) {
        brew(context, "black_tea", 0x7A3A1A).strength(0).food(1, 0.3F).effect(StatusEffects.HASTE, 600).hot()
            .clears(Dorwinion.DROWSY).register();
        brew(context, "chamomile_tea", 0xE6D27A).strength(0).food(1, 0.3F).hot()
            .clears(StatusEffectRegistryME.HALLUCINATION, StatusEffects.BLINDNESS).register();
        brew(context, "dandelion_tea", 0xE8C03A).strength(0).food(1, 0.4F).effect(StatusEffects.SATURATION, 1).hot()
            .register();
        brew(context, "elanor_tea", 0xF2C94C).strength(0).food(1, 0.4F).effect(StatusEffects.HASTE, 400).hot()
            .register();
        brew(context, "ginger_tea", 0xD9A441).strength(0).food(2, 0.5F).effect(StatusEffects.REGENERATION, 80).hot()
            .register();
        brew(context, "green_tea", 0xA8B65A).strength(0).food(1, 0.3F).effect(StatusEffects.REGENERATION, 60).hot()
            .register();
        brew(context, "honeyed_green_tea", 0xB8B45A).strength(0).food(2, 0.4F).effect(StatusEffects.REGENERATION, 60)
            .hot().register();
        brew(context, "lavender_tea", 0xB79FD9).strength(0).food(1, 0.4F).hot().clears(BrewEffects.MERRY).register();
        brew(context, "milky_black_tea", 0xA9774C).strength(0).food(3, 0.5F).effect(StatusEffects.HASTE, 600).hot()
            .clears(Dorwinion.DROWSY).register();
        brew(context, "mint_tea", 0xA8C878).strength(0).food(1, 0.3F).hot()
            .clears(StatusEffects.NAUSEA, StatusEffects.HUNGER).register();
        brew(context, "nettle_tea", 0x7E9A4E).strength(0).food(1, 0.3F).effect(StatusEffects.HASTE, 400).hot()
            .register();
        brew(context, "rose_hip_tea", 0xCC3333).strength(0).food(2, 0.4F).hot().register();
        brew(context, "simbelmyne_tea", 0xCFE3D8).strength(0).food(1, 0.4F).effect(Drinks.HEARTY, 600).hot().register();
    }

    // Coffees and chocolate, cordials and syrups, tinctures and the elven draughts.
    private static void warmers(Registerable<Brew> context) {
        brew(context, "athelas_tincture", 0x9FD4A0).strength(0).food(1, 0.4F).effect(StatusEffects.REGENERATION, 300)
            .hot()
            .clears(StatusEffects.POISON, StatusEffects.WITHER, StatusEffects.DARKNESS, StatusEffects.NAUSEA,
            DeepCreatures.DREAD, StatusEffectRegistryME.ENSHROUDED)
            .register();
        brew(context, "cardamom_coffee", 0x4A3220).strength(0).food(1, 0.3F).effect(StatusEffects.HASTE, 1800).hot()
            .clears(Dorwinion.DROWSY).register();
        brew(context, "coffee", 0x3B2314).strength(0).food(1, 0.3F).effect(StatusEffects.HASTE, 1200).hot()
            .clears(Dorwinion.DROWSY).register();
        brew(context, "elderberry_syrup", 0x4E1E48).strength(0).food(2, 0.4F).effect(Drinks.WARMED, 1200).hot()
            .register();
        brew(context, "elderflower_cordial", 0xEDE6B8).strength(0).food(1, 0.3F).effect(StatusEffects.REGENERATION, 60)
            .hot().register();
        brew(context, "honeyed_coffee", 0x4E2E16).strength(0).food(2, 0.4F).effect(StatusEffects.HASTE, 1200).hot()
            .clears(Dorwinion.DROWSY).register();
        brew(context, "hot_chocolate", 0x5A3520).strength(0).food(4, 0.6F).frothy().foam(0xE8D8C0).hot().register();
        brew(context, "milky_coffee", 0x8A6440).strength(0).food(3, 0.5F).effect(StatusEffects.HASTE, 1200).hot()
            .clears(Dorwinion.DROWSY).register();
        brew(context, "miruvor", 0xF3EFD8).strength(0).food(4, 1.0F).effect(StatusEffects.SATURATION, 1)
            .effect(StatusEffects.STRENGTH, 600).aging(4.0F).register();
        brew(context, "niphredil_draught", 0xE8EEF5).strength(0).food(1, 0.4F).effect(StatusEffects.NIGHT_VISION, 600)
            .hot().register();
    }

    // Milk, buttermilk and the ent draughts.
    private static void plain(Registerable<Brew> context) {
        brew(context, "buttermilk", 0xEFEAD8).strength(0).food(3, 0.6F).register();
        brew(context, "clear_spring_ent_draught", 0xBFD27A).strength(0).food(2, 0.4F)
            .effect(StatusEffects.REGENERATION, 600).effect(StatusEffects.HASTE, 3600).effect(EntJars.REFRESHED, 12000)
            .register();
        brew(context, "deep_root_ent_draught", 0xA0702C).strength(0).food(4, 1.2F).effect(Drinks.HEARTY, 3600, 1)
            .effect(EntJars.ENT_GROWN, 12000).register();
        brew(context, "milk", 0xF6F3EA).strength(0).food(2, 0.4F).register();
    }
}

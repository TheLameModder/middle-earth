package net.sevenstars.middleearth.features.cooking.datagen;

import net.sevenstars.middleearth.datageneration.providers.models.ItemModelKit;
import net.sevenstars.middleearth.features.cooking.CookingItems;
import net.sevenstars.middleearth.features.cooking.bakery.BakeryItems;
import net.sevenstars.middleearth.features.cooking.barley.BarleyItems;
import net.sevenstars.middleearth.features.cooking.berry.BerryItems;
import net.sevenstars.middleearth.features.cooking.brew.BrewItems;
import net.sevenstars.middleearth.features.cooking.caraway.CarawayItems;
import net.sevenstars.middleearth.features.cooking.herb.HerbItems;
import net.sevenstars.middleearth.features.cooking.lembas.LembasItems;
import net.sevenstars.middleearth.features.cooking.orchard.OrchardItems;
import net.sevenstars.middleearth.features.cooking.plantation.PlantationItems;
import net.sevenstars.middleearth.features.cooking.salt.SaltBlocks;

import static net.sevenstars.middleearth.datageneration.providers.models.ItemModelKit.item;
import static net.sevenstars.middleearth.datageneration.providers.models.ItemModelKit.vanillaItem;

/**
 * Datagen: the item icons of the kitchen: herbs, orchard fruit, berries, grains and baking, brews and
 * their vessels, cheeses. Most are a flat icon of the same name; the vessel and cheese models are the layers
 * the drinkware and cheese definitions tint.
 */
public final class CookingItemModels {
    private CookingItemModels() {
    }

    public static void generate(ItemModelKit kit) {
        orchard(kit);
        barley(kit);
        cooking(kit);
        plantation(kit);
        berry(kit);
        caraway(kit);
        bakery(kit);
        lembas(kit);
        salt(kit);
        brew(kit);
        herb(kit);
        models(kit);
        layered(kit);
        herbs(kit);
    }

    // The orchard items, each a flat icon.
    private static void orchard(ItemModelKit kit) {
        kit.flat(OrchardItems.ALMONDS);
        kit.flat(OrchardItems.APPLE_PIE);
        kit.flat(OrchardItems.APPLE_TART);
        kit.flat(OrchardItems.APRICOT);
        kit.flat(OrchardItems.CHERRIES);
        kit.flat(OrchardItems.CURED_OLIVES);
        kit.flat(OrchardItems.DATES);
        kit.flat(OrchardItems.FIG);
        kit.flat(OrchardItems.FLOUR);
        kit.flat(OrchardItems.FRIED_FISH);
        kit.flat(OrchardItems.LEMON);
        kit.flat(OrchardItems.MULBERRIES);
        kit.flat(OrchardItems.OLIVE_BREAD);
        kit.flat(OrchardItems.OLIVE_OIL);
        kit.flat(OrchardItems.OLIVES);
        kit.flat(OrchardItems.PEAR);
        kit.flat(OrchardItems.PLUM);
        kit.flat(OrchardItems.POMEGRANATE);
        kit.flat(OrchardItems.WALNUTS);
    }

    // The barley items, each a flat icon.
    private static void barley(ItemModelKit kit) {
        kit.flat(BarleyItems.BARLEY);
        kit.flat(BarleyItems.BARLEY_BREAD);
        kit.flat(BarleyItems.MALT);
        kit.flat(BarleyItems.SMOKED_MALT);
        kit.flat(BarleyItems.SPROUTED_BARLEY);
    }

    // The cooking items, each a flat icon.
    private static void cooking(ItemModelKit kit) {
        kit.flat(CookingItems.BEEF_HAUNCH);
        kit.flat(CookingItems.CINNAMON);
        kit.flat(CookingItems.CLOVES);
        kit.flat(CookingItems.COOKED_CRAB_CLAW);
        kit.flat(CookingItems.COOKED_POULTRY_LEG);
        kit.flat(CookingItems.COOKED_POULTRY_NIBBLES);
        kit.flat(CookingItems.HORSE_HAUNCH);
        kit.flat(CookingItems.MUTTON_LEG);
        kit.flat(CookingItems.NUTMEG);
        kit.flat(CookingItems.SALT);
        kit.flat(CookingItems.VENISON_HAUNCH);
        kit.flat(CookingItems.STEW, vanillaItem("mushroom_stew"));
        kit.flat(CookingItems.WHOLE_PIG, vanillaItem("porkchop"));
    }

    // The plantation items, each a flat icon.
    private static void plantation(ItemModelKit kit) {
        kit.flat(PlantationItems.BLACK_TEA_LEAVES);
        kit.flat(PlantationItems.GREEN_COFFEE_BEANS);
        kit.flat(PlantationItems.GREEN_TEA_LEAVES);
        kit.flat(PlantationItems.ROASTED_COFFEE_BEANS);
    }

    // The berry items, each a flat icon.
    private static void berry(ItemModelKit kit) {
        kit.flat(BerryItems.BLACKBERRY_JAM);
        kit.flat(BerryItems.BLUEBERRY_JAM);
        kit.flat(BerryItems.BREAD_AND_JAM);
        kit.flat(BerryItems.COOKED_BACON);
        kit.flat(BerryItems.MUSHROOMS_AND_BACON);
        kit.flat(BerryItems.MYRTLE_BERRIES);
        kit.flat(BerryItems.RASPBERRY_JAM);
        kit.flat(BerryItems.ROWAN_JELLY);
    }

    // The caraway items, each a flat icon.
    private static void caraway(ItemModelKit kit) {
        kit.flat(CarawayItems.CARAWAY_BREAD);
        kit.flat(CarawayItems.SEED_CAKE);
    }

    // The bakery items, each a flat icon.
    private static void bakery(ItemModelKit kit) {
        kit.flat(BakeryItems.HONEY_CAKE);
    }

    // The lembas items, each a flat icon.
    private static void lembas(ItemModelKit kit) {
        kit.flat(LembasItems.LEMBAS_GRAIN);
        kit.flat(LembasItems.UNWRAPPED_LEMBAS);
    }

    // The salt items, each a flat icon.
    private static void salt(ItemModelKit kit) {
        kit.flat(SaltBlocks.PINK_SALT);
    }

    // The brew items, each a flat icon.
    private static void brew(ItemModelKit kit) {
        kit.flat(BrewItems.RED_GRAPES);
        kit.flat(BrewItems.WHITE_GRAPES);
    }

    // The herb items, each a flat icon.
    private static void herb(ItemModelKit kit) {
        kit.flat(HerbItems.STEWED_CONEY);
        kit.flat(HerbItems.TRUFFLE);
        kit.flat(HerbItems.TRUFFLE_OIL);
    }

    // Models with no item of their own, used by hand-made definitions or renderers.
    private static void models(ItemModelKit kit) {
        kit.model("vessel/icon/ceramic_cup");
        kit.model("vessel/icon/copper_cup");
        kit.model("vessel/icon/decanter");
        kit.model("vessel/icon/gold_cup");
        kit.model("vessel/icon/iron_tankard");
        kit.model("vessel/icon/rope_tankard");
        kit.model("vessel/icon/silver_cup");
        kit.model("vessel/icon/wide_bottle");
        kit.model("vessel/icon/wine_bottle");
        kit.model("vessel/icon/wine_glass");
        kit.model("vessel/icon/wooden_cup");
        kit.model("vessel/icon/wooden_tankard");
    }

    // Layered models; the definitions that use them tint the upper layers.
    private static void layered(ItemModelKit kit) {
        kit.layered("brew_base_bottle", vanillaItem("potion_overlay"), vanillaItem("potion"));
        kit.layered("brew_base_bucket", vanillaItem("bucket"), item("brew_base_bucket_fluid"));
        kit.layered("cheese_curd", item("cheese_curd"), item("cheese_curd_wrap"));
        kit.layered("cheese_wedge", item("cheese_wedge_rind"), item("cheese_wedge"));
        kit.layered("cheese_wheel", item("cheese_wheel_rind"), item("cheese_wheel"));
        kit.layered("vessel/icon/ceramic_cup_filled", item("vessel/icon/ceramic_cup"),
            item("vessel/icon/ceramic_cup_liquid"));
        kit.layered("vessel/icon/ceramic_cup_sparkling", item("vessel/icon/ceramic_cup"),
            item("vessel/icon/ceramic_cup_liquid"), item("vessel/icon/ceramic_cup_bubbles"));
        kit.layered("vessel/icon/copper_cup_filled", item("vessel/icon/copper_cup"),
            item("vessel/icon/copper_cup_liquid"));
        kit.layered("vessel/icon/copper_cup_sparkling", item("vessel/icon/copper_cup"),
            item("vessel/icon/copper_cup_liquid"), item("vessel/icon/copper_cup_bubbles"));
        kit.layered("vessel/icon/decanter_filled", item("vessel/icon/decanter"), item("vessel/icon/decanter_liquid"));
        kit.layered("vessel/icon/decanter_sparkling", item("vessel/icon/decanter"),
            item("vessel/icon/decanter_liquid"), item("vessel/icon/decanter_bubbles"));
        kit.layered("vessel/icon/gold_cup_filled", item("vessel/icon/gold_cup"), item("vessel/icon/gold_cup_liquid"));
        kit.layered("vessel/icon/gold_cup_sparkling", item("vessel/icon/gold_cup"),
            item("vessel/icon/gold_cup_liquid"), item("vessel/icon/gold_cup_bubbles"));
        kit.layered("vessel/icon/iron_tankard_filled", item("vessel/icon/iron_tankard"),
            item("vessel/icon/iron_tankard_liquid"));
        kit.layered("vessel/icon/iron_tankard_frothy", item("vessel/icon/iron_tankard_frothy"),
            item("vessel/icon/iron_tankard_foam"));
        kit.layered("vessel/icon/iron_tankard_sparkling", item("vessel/icon/iron_tankard"),
            item("vessel/icon/iron_tankard_liquid"), item("vessel/icon/iron_tankard_bubbles"));
        kit.layered("vessel/icon/rope_tankard_filled", item("vessel/icon/rope_tankard"),
            item("vessel/icon/rope_tankard_liquid"));
        kit.layered("vessel/icon/rope_tankard_frothy", item("vessel/icon/rope_tankard_frothy"),
            item("vessel/icon/rope_tankard_foam"));
        kit.layered("vessel/icon/rope_tankard_sparkling", item("vessel/icon/rope_tankard"),
            item("vessel/icon/rope_tankard_liquid"), item("vessel/icon/rope_tankard_bubbles"));
        kit.layered("vessel/icon/silver_cup_filled", item("vessel/icon/silver_cup"),
            item("vessel/icon/silver_cup_liquid"));
        kit.layered("vessel/icon/silver_cup_sparkling", item("vessel/icon/silver_cup"),
            item("vessel/icon/silver_cup_liquid"), item("vessel/icon/silver_cup_bubbles"));
        kit.layered("vessel/icon/wine_glass_filled", item("vessel/icon/wine_glass"),
            item("vessel/icon/wine_glass_liquid"));
        kit.layered("vessel/icon/wine_glass_sparkling", item("vessel/icon/wine_glass"),
            item("vessel/icon/wine_glass_liquid"), item("vessel/icon/wine_glass_bubbles"));
        kit.layered("vessel/icon/wooden_cup_filled", item("vessel/icon/wooden_cup"),
            item("vessel/icon/wooden_cup_liquid"));
        kit.layered("vessel/icon/wooden_cup_sparkling", item("vessel/icon/wooden_cup"),
            item("vessel/icon/wooden_cup_liquid"), item("vessel/icon/wooden_cup_bubbles"));
        kit.layered("vessel/icon/wooden_tankard_filled", item("vessel/icon/wooden_tankard"),
            item("vessel/icon/wooden_tankard_liquid"));
        kit.layered("vessel/icon/wooden_tankard_frothy", item("vessel/icon/wooden_tankard_frothy"),
            item("vessel/icon/wooden_tankard_foam"));
        kit.layered("vessel/icon/wooden_tankard_sparkling", item("vessel/icon/wooden_tankard"),
            item("vessel/icon/wooden_tankard_liquid"), item("vessel/icon/wooden_tankard_bubbles"));
    }

    // Every herb, fresh and dried.
    private static void herbs(ItemModelKit kit) {
        HerbItems.FRESH.values().forEach(kit::flat);
        HerbItems.DRIED.values().forEach(kit::flat);
    }
}

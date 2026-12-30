package net.sevenstars.middleearth.features.meals.datagen;

import net.minecraft.recipe.Ingredient;
import net.minecraft.registry.Registerable;
import net.minecraft.registry.RegistryKey;

import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.datageneration.providers.dynamic.BootstrapItems;
import net.sevenstars.middleearth.features.cooking.cheese.Cheese;
import net.sevenstars.middleearth.features.cooking.datagen.CookingTagContent;
import net.sevenstars.middleearth.features.dishes.Dishes;
import net.sevenstars.middleearth.features.meals.Meals;
import net.sevenstars.middleearth.features.meals.Pairing;

import java.util.Arrays;

/**
 * Datagen: the pairings, one dish and the brews that go with it. Eating the dish with one of them in hand gives
 * a short spell of being well fed, a small meal on its own.
 */
public final class PairingContent {
    // how long a pairing keeps one well fed, as the pairing file reads it when left out
    private static final int PAIRING_SECONDS = 120;

    private PairingContent() {
    }

    public static void bootstrap(Registerable<Pairing> context) {
        pairings(context);
    }

    // Every pairing, by its id.
    private static void pairings(Registerable<Pairing> context) {
        pair(context, "ale_and_pork_pie", Ingredient.ofItem(Dishes.PORK_PIE), "ale", "shire_ale", "bree_beer");
        pair(context, "beer_and_fish_and_chips", Ingredient.ofItem(Dishes.FISH_AND_CHIPS), "bree_beer", "ale",
            "small_beer");
        pair(context, "coffee_and_date_cakes", Ingredient.ofItem(Dishes.DATE_CAKES), "cardamom_coffee", "coffee");
        pair(context, "mead_and_roasts", BootstrapItems.tag(context, CookingTagContent.ROASTS), "mead", "spiced_mead",
            "juniper_mead", "beorns_mead");
        pair(context, "millet_beer_and_porridge", Ingredient.ofItem(Dishes.MILLET_PORRIDGE), "millet_beer");
        pair(context, "stout_and_oatcakes", Ingredient.ofItem(Dishes.OATCAKES), "stout", "porter");
        pair(context, "tea_and_scones", Ingredient.ofItem(Dishes.BUTTERED_SCONES), "black_tea", "milky_black_tea",
            "green_tea", "chamomile_tea", "mint_tea");
        pair(context, "wine_and_cheese", Ingredient.ofItem(Cheese.WEDGE), "red_wine", "white_wine", "dorwinion_wine");
        pair(context, "wine_and_elven_bread", Ingredient.ofItem(Dishes.ELVEN_FRUIT_AND_NUT_BREAD), "white_wine",
            "red_wine", "dorwinion_wine");
    }

    private static void pair(Registerable<Pairing> context, String id, Ingredient dish, String... drinks) {
        context.register(RegistryKey.of(Meals.PAIRING, MiddleEarth.id(id)),
            new Pairing(dish, Arrays.stream(drinks).map(MiddleEarth::id).toList(), PAIRING_SECONDS));
    }
}

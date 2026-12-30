package net.sevenstars.middleearth.features.drinks.datagen;

import net.sevenstars.middleearth.datageneration.providers.models.ItemModelKit;
import net.sevenstars.middleearth.features.drinks.DrinkIngredients;

/**
 * Datagen: the item icons of the drink ingredients, each a flat icon.
 */
public final class DrinkItemModels {
    private DrinkItemModels() {
    }

    public static void generate(ItemModelKit kit) {
        drinkIngredients(kit);
    }

    // The drink ingredients items, each a flat icon.
    private static void drinkIngredients(ItemModelKit kit) {
        kit.flat(DrinkIngredients.BUTTER);
        kit.flat(DrinkIngredients.CREAM);
        kit.flat(DrinkIngredients.ELDERFLOWERS);
    }
}

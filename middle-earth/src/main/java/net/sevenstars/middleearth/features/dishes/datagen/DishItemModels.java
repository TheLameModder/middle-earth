package net.sevenstars.middleearth.features.dishes.datagen;

import net.sevenstars.middleearth.datageneration.providers.models.ItemModelKit;
import net.sevenstars.middleearth.features.dishes.DishIngredients;
import net.sevenstars.middleearth.features.dishes.Dishes;

/**
 * Datagen: the item icons of the dishes and their ingredients, each a flat icon.
 */
public final class DishItemModels {
    private DishItemModels() {
    }

    public static void generate(ItemModelKit kit) {
        dishes(kit);
        dishIngredients(kit);
    }

    // The dishes items, each a flat icon.
    private static void dishes(ItemModelKit kit) {
        kit.flat(Dishes.BOILED_TATERS);
        kit.flat(Dishes.BREE_BLACKBERRY_TART);
        kit.flat(Dishes.BUTTERED_SCONES);
        kit.flat(Dishes.COLD_CHICKEN_AND_PICKLES);
        kit.flat(Dishes.DATE_CAKES);
        kit.flat(Dishes.ELVEN_FRUIT_AND_NUT_BREAD);
        kit.flat(Dishes.FARMER_MAGGOTS_MUSHROOM_PIE);
        kit.flat(Dishes.FISH_AND_CHIPS);
        kit.flat(Dishes.MASHED_TATERS);
        kit.flat(Dishes.MILLET_PORRIDGE);
        kit.flat(Dishes.MINCE_PIE);
        kit.flat(Dishes.OATCAKES);
        kit.flat(Dishes.PORK_PIE);
        kit.flat(Dishes.SECOND_BREAKFAST);
        kit.flat(Dishes.SPICED_LAMB);
        kit.flat(Dishes.VENISON_WITH_ROWAN_JELLY);
    }

    // The dish ingredients items, each a flat icon.
    private static void dishIngredients(ItemModelKit kit) {
        kit.flat(DishIngredients.CLOTTED_CREAM);
        kit.flat(DishIngredients.DRIED_BLIND_CAVE_FISH);
        kit.flat(DishIngredients.DRIED_CARP);
        kit.flat(DishIngredients.DRIED_COD);
        kit.flat(DishIngredients.DRIED_MEAT);
        kit.flat(DishIngredients.DRIED_PERCH);
        kit.flat(DishIngredients.DRIED_PIKE);
        kit.flat(DishIngredients.DRIED_SALMON);
        kit.flat(DishIngredients.DRIED_STURGEON);
        kit.flat(DishIngredients.PICKLES);
        kit.flat(DishIngredients.SMOKED_BLIND_CAVE_FISH);
        kit.flat(DishIngredients.SMOKED_CARP);
        kit.flat(DishIngredients.SMOKED_COD);
        kit.flat(DishIngredients.SMOKED_PERCH);
        kit.flat(DishIngredients.SMOKED_PIKE);
        kit.flat(DishIngredients.SMOKED_SALMON);
        kit.flat(DishIngredients.SMOKED_STURGEON);
    }
}

package net.sevenstars.middleearth.features.dishes.datagen;

import net.minecraft.item.Items;
import net.minecraft.recipe.book.RecipeCategory;

import net.sevenstars.middleearth.block.registration.NatureBlockRegistryME;
import net.sevenstars.middleearth.datageneration.providers.recipes.RecipeKit;
import net.sevenstars.middleearth.features.building.WoodBlockSetRegistryME;
import net.sevenstars.middleearth.features.cooking.CookingItems;
import net.sevenstars.middleearth.features.cooking.berry.BerryItems;
import net.sevenstars.middleearth.features.cooking.datagen.CookingTagContent;
import net.sevenstars.middleearth.features.cooking.lembas.LembasItems;
import net.sevenstars.middleearth.features.cooking.orchard.OrchardItems;
import net.sevenstars.middleearth.features.curing.SaltingRecipe;
import net.sevenstars.middleearth.features.dishes.DishIngredients;
import net.sevenstars.middleearth.features.dishes.Dishes;
import net.sevenstars.middleearth.features.drinks.DrinkIngredients;
import net.sevenstars.middleearth.item.FoodItemsME;
import net.sevenstars.of_beasts_and_wild_things.item.ItemsWT;

/**
 * Datagen: the crafting recipes of the dishes: each dish laid together from its makings.
 */
public final class DishRecipeContent {
    private DishRecipeContent() {
    }

    public static void generate(RecipeKit kit) {
        dishes(kit);
    }

    // The dishes of the table, each from its raw makings.
    private static void dishes(RecipeKit kit) {
        kit.shapeless("bree_blackberry_tart", RecipeCategory.FOOD, Dishes.BREE_BLACKBERRY_TART, 1)
                .input(BerryItems.BLACKBERRIES, BerryItems.BLACKBERRIES, OrchardItems.FLOUR, Items.SUGAR)
                .offer();
        kit.shapeless("buttered_scones", RecipeCategory.FOOD, Dishes.BUTTERED_SCONES, 3)
                .input(OrchardItems.FLOUR, OrchardItems.FLOUR, DrinkIngredients.BUTTER, DishIngredients.CLOTTED_CREAM)
                .offer();
        kit.shapeless("cold_chicken_and_pickles", RecipeCategory.FOOD, Dishes.COLD_CHICKEN_AND_PICKLES, 1)
                .input(Items.COOKED_CHICKEN, DishIngredients.PICKLES)
                .offer();
        kit.shapeless("date_cakes", RecipeCategory.FOOD, Dishes.DATE_CAKES, 2)
                .input(OrchardItems.DATES, OrchardItems.DATES, OrchardItems.FLOUR, DrinkIngredients.CARDAMOM_PODS)
                .offer();
        kit.shapeless("elven_fruit_and_nut_bread", RecipeCategory.FOOD, Dishes.ELVEN_FRUIT_AND_NUT_BREAD, 1)
                .input(OrchardItems.FLOUR)
                .input(CookingTagContent.NUTS)
                .input(CookingTagContent.ORCHARD_FRUIT)
                .input(Items.HONEY_BOTTLE)
                .offer();
        kit.shapeless("farmer_maggots_mushroom_pie", RecipeCategory.FOOD, Dishes.FARMER_MAGGOTS_MUSHROOM_PIE, 1)
                .input(OrchardItems.FLOUR, DrinkIngredients.BUTTER, NatureBlockRegistryME.WHITE_MUSHROOM.asItem(),
                        NatureBlockRegistryME.WHITE_MUSHROOM.asItem())
                .offer();
        kit.shapeless("fish_and_chips", RecipeCategory.FOOD, Dishes.FISH_AND_CHIPS, 1)
                .input(OrchardItems.FRIED_FISH, Items.BAKED_POTATO)
                .offer();
        kit.shapeless("mashed_taters", RecipeCategory.FOOD, Dishes.MASHED_TATERS, 1)
                .input(Dishes.BOILED_TATERS, DrinkIngredients.BUTTER)
                .offer();
        kit.shapeless("mince_pie", RecipeCategory.FOOD, Dishes.MINCE_PIE, 2)
                .input(OrchardItems.FLOUR, DrinkIngredients.BUTTER, Items.APPLE, OrchardItems.PLUM,
                        CookingItems.CINNAMON)
                .offer();
        kit.shapeless("pork_pie", RecipeCategory.FOOD, Dishes.PORK_PIE, 1)
                .input(OrchardItems.FLOUR, DrinkIngredients.BUTTER, Items.COOKED_PORKCHOP)
                .offer();
        kit.shapeless("second_breakfast", RecipeCategory.FOOD, Dishes.SECOND_BREAKFAST, 1)
                .input(BerryItems.COOKED_BACON, FoodItemsME.BOILED_EGG, NatureBlockRegistryME.WHITE_MUSHROOM.asItem(),
                        Items.BAKED_POTATO, Items.BREAD)
                .offer();
        kit.shapeless("venison_with_rowan_jelly", RecipeCategory.FOOD, Dishes.VENISON_WITH_ROWAN_JELLY, 1)
                .input(ItemsWT.COOKED_VENISON, BerryItems.ROWAN_JELLY)
                .offer();
        kit.shapeless("oatcakes", RecipeCategory.FOOD, Dishes.OATCAKES, 3)
                .input(DishIngredients.OATS, DishIngredients.OATS)
                .input(SaltingRecipe.SALT)
                .offer();
        kit.shapeless("cram", RecipeCategory.FOOD, FoodItemsME.CRAM, 3)
                .input(OrchardItems.FLOUR, OrchardItems.FLOUR, OrchardItems.FLOUR)
                .input(SaltingRecipe.SALT)
                .offer();
        kit.shapeless("lembas_from_unwrapped_lembas", RecipeCategory.FOOD, FoodItemsME.LEMBAS, 1)
                .input(LembasItems.UNWRAPPED_LEMBAS, WoodBlockSetRegistryME.MALLORN_SET.leaves)
                .offer();
    }
}

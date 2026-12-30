package net.sevenstars.middleearth.features.farming.datagen;

import net.minecraft.item.Items;
import net.minecraft.recipe.book.RecipeCategory;

import net.sevenstars.middleearth.block.registration.DecorativeBlockRegistryME;
import net.sevenstars.middleearth.datageneration.providers.recipes.RecipeKit;
import net.sevenstars.middleearth.features.cooking.brew.BrewItems;
import net.sevenstars.middleearth.features.dishes.DishIngredients;
import net.sevenstars.middleearth.features.farming.stake.StakedCrops;
import net.sevenstars.middleearth.features.wildlife.saddlebags.Saddlebags;
import net.sevenstars.middleearth.item.FoodItemsME;
import net.sevenstars.middleearth.item.ResourceItemsME;

/**
 * Datagen: the farm's recipes: crop stakes, grape seeds, cooked green beans, horse feed and saddlebags.
 */
public final class FarmRecipeContent {
    private FarmRecipeContent() {
    }

    public static void generate(RecipeKit kit) {
        farming(kit);
    }

    // Crop stakes, seeds, horse feed and the saddlebags.
    private static void farming(RecipeKit kit) {
        kit.shapeless("crop_stake", RecipeCategory.MISC, StakedCrops.CROP_STAKE_ITEM, 3)
                .input(Items.STICK, Items.STICK, Items.STRING)
                .offer();
        kit.shapeless("red_grape_seeds", RecipeCategory.MISC, StakedCrops.RED_GRAPE_SEEDS, 1)
                .input(BrewItems.RED_GRAPES)
                .offer();
        kit.shapeless("white_grape_seeds", RecipeCategory.MISC, StakedCrops.WHITE_GRAPE_SEEDS, 1)
                .input(BrewItems.WHITE_GRAPES)
                .offer();
        kit.cookedFood(StakedCrops.GREEN_BEANS, StakedCrops.COOKED_GREEN_BEANS);
        kit.shapeless("sack_of_horsefeed_from_oats", RecipeCategory.MISC, FoodItemsME.SACK_OF_HORSEFEED, 1)
                .input(DishIngredients.OATS, Items.HAY_BLOCK, Items.APPLE)
                .offer();
        kit.shaped("saddlebags", RecipeCategory.TOOLS, Saddlebags.SADDLEBAGS, 1)
                .pattern("NRN", "LFL", "L L")
                .key('N', Items.IRON_NUGGET)
                .key('R', DecorativeBlockRegistryME.ROPE.asItem())
                .key('L', Items.LEATHER)
                .key('F', ResourceItemsME.FABRIC)
                .offer();
    }
}

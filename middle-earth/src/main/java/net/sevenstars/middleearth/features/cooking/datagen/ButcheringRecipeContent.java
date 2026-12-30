package net.sevenstars.middleearth.features.cooking.datagen;

import net.minecraft.item.Item;
import net.minecraft.item.ItemConvertible;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.recipe.Ingredient;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;

import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.datageneration.providers.recipes.RecipeKit;
import net.sevenstars.middleearth.features.cooking.CookingItems;
import net.sevenstars.middleearth.features.cooking.berry.BerryItems;
import net.sevenstars.middleearth.features.cooking.recipe.ButcheringRecipe;
import net.sevenstars.of_beasts_and_wild_things.item.ItemsWT;

/**
 * Datagen: the butchering recipes: a dagger cuts raw meat into smaller pieces, such as a porkchop into bacon or a
 * bird into poultry legs. The bigger birds (goose and swan) give three legs, the rest two.
 */
public final class ButcheringRecipeContent {
    // the item tags gather every dagger the mod adds
    private static final TagKey<Item> DAGGERS = TagKey.of(RegistryKeys.ITEM, MiddleEarth.id("daggers"));
    private static final int PIECES = 2;
    private static final int BIG_BIRD_LEGS = 3;

    private ButcheringRecipeContent() {
    }

    public static void generate(RecipeKit kit) {
        butcher(kit, "raw_bacon_from_porkchop", Items.PORKCHOP, BerryItems.RAW_BACON, PIECES);
        butcher(kit, "raw_crab_claw_from_crab", CookingItems.RAW_CRAB, CookingItems.RAW_CRAB_CLAW, PIECES);
        butcher(kit, "raw_poultry_leg_from_chicken", Items.CHICKEN, CookingItems.RAW_POULTRY_LEG, PIECES);
        butcher(kit, "raw_poultry_leg_from_duck", ItemsWT.RAW_DUCK, CookingItems.RAW_POULTRY_LEG, PIECES);
        butcher(kit, "raw_poultry_leg_from_goose", ItemsWT.RAW_GOOSE, CookingItems.RAW_POULTRY_LEG, BIG_BIRD_LEGS);
        butcher(kit, "raw_poultry_leg_from_pheasant", ItemsWT.RAW_POULTRY, CookingItems.RAW_POULTRY_LEG, PIECES);
        butcher(kit, "raw_poultry_leg_from_swan", ItemsWT.RAW_SWAN, CookingItems.RAW_POULTRY_LEG, BIG_BIRD_LEGS);
        butcher(kit, "raw_poultry_nibbles", CookingItems.RAW_POULTRY_LEG, CookingItems.RAW_POULTRY_NIBBLES, PIECES);
    }

    private static void butcher(RecipeKit kit, String id, ItemConvertible meat, ItemConvertible pieces, int count) {
        kit.special(id, new ButcheringRecipe(kit.tag(DAGGERS), Ingredient.ofItem(meat), new ItemStack(pieces, count)));
    }
}

package net.sevenstars.middleearth.features.cooking.datagen;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.recipe.book.CraftingRecipeCategory;
import net.minecraft.recipe.book.RecipeCategory;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.Identifier;

import net.sevenstars.middleearth.datageneration.providers.recipes.RecipeKit;
import net.sevenstars.middleearth.features.building.WoodBlockSetRegistryME;
import net.sevenstars.middleearth.features.cooking.CookingBlocks;
import net.sevenstars.middleearth.features.cooking.CookingItems;
import net.sevenstars.middleearth.features.cooking.bakery.BakeryItems;
import net.sevenstars.middleearth.features.cooking.barley.BarleyItems;
import net.sevenstars.middleearth.features.cooking.berry.BerryItems;
import net.sevenstars.middleearth.features.cooking.brew.BrewItems;
import net.sevenstars.middleearth.features.cooking.brew.Dorwinion;
import net.sevenstars.middleearth.features.cooking.caraway.CarawayItems;
import net.sevenstars.middleearth.features.cooking.herb.HerbBlocks;
import net.sevenstars.middleearth.features.cooking.orchard.OrchardItems;
import net.sevenstars.middleearth.features.cooking.plantation.PlantationItems;
import net.sevenstars.middleearth.features.curing.SaltingRecipe;
import net.sevenstars.middleearth.features.drinks.DrinkIngredients;
import net.sevenstars.middleearth.features.remedies.PoulticeRecipe;
import net.sevenstars.middleearth.features.remedies.Remedies;
import net.sevenstars.middleearth.features.storage.StorageItems;
import net.sevenstars.middleearth.item.FoodItemsME;
import net.sevenstars.middleearth.item.ResourceItemsME;
import net.sevenstars.of_beasts_and_wild_things.item.ItemsWT;

/**
 * Datagen: the kitchen's recipes: bakes, kegs, drinking vessels, kitchen tools, the cooked foods and the special
 * recipes for poultices and salting.
 */
public final class CookingRecipeContent {
    private CookingRecipeContent() {
    }

    public static void generate(RecipeKit kit) {
        bakes(kit);
        kegs(kit);
        vessels(kit);
        kitchen(kit);
        cookedFoods(kit);
    }

    // Flour and the breads, pies and cakes baked from it.
    private static void bakes(RecipeKit kit) {
        kit.shapeless("apple_pie", RecipeCategory.MISC, OrchardItems.APPLE_PIE, 1)
                .input(Items.APPLE, Items.APPLE, Items.WHEAT, Items.SUGAR)
                .input(CookingTagContent.EGGS)
                .offer();
        kit.shapeless("apple_tart", RecipeCategory.MISC, OrchardItems.APPLE_TART, 1)
                .input(Items.APPLE, Items.WHEAT, Items.SUGAR)
                .offer();
        kit.shapeless("flour_from_barley", RecipeCategory.MISC, OrchardItems.FLOUR, 1)
                .input(BarleyItems.BARLEY)
                .offer();
        kit.shapeless("flour_from_wheat", RecipeCategory.MISC, OrchardItems.FLOUR, 1)
                .input(Items.WHEAT)
                .offer();
        kit.shapeless("olive_bread", RecipeCategory.MISC, OrchardItems.OLIVE_BREAD, 1)
                .input(Items.WHEAT, Items.WHEAT, Items.WHEAT, OrchardItems.OLIVES, OrchardItems.OLIVE_OIL)
                .offer();
        kit.shapeless("caraway_bread", RecipeCategory.MISC, CarawayItems.CARAWAY_BREAD, 1)
                .input(OrchardItems.FLOUR, OrchardItems.FLOUR, OrchardItems.FLOUR, CarawayItems.CARAWAY_SEEDS)
                .offer();
        kit.shapeless("seed_cake", RecipeCategory.MISC, CarawayItems.SEED_CAKE, 1)
                .input(CarawayItems.CARAWAY_SEEDS, OrchardItems.FLOUR, Items.SUGAR)
                .input(CookingTagContent.EGGS)
                .offer();
        kit.shapeless("bread_and_jam", RecipeCategory.MISC, BerryItems.BREAD_AND_JAM, 1)
                .input(Items.BREAD)
                .input(CookingTagContent.JAMS)
                .offer();
        kit.shapeless("honey_cake", RecipeCategory.FOOD, BakeryItems.HONEY_CAKE, 2)
                .input(OrchardItems.FLOUR, OrchardItems.FLOUR, Items.HONEY_BOTTLE, Items.EGG)
                .offer();
        kit.shaped("barley_bread", RecipeCategory.FOOD, BarleyItems.BARLEY_BREAD, 1)
                .pattern("###")
                .key('#', BarleyItems.BARLEY)
                .offer();
    }

    // Kegs and big kegs; a mulberry or walnut keg keeps its wood, and a big keg is built of kegs of one wood.
    private static void kegs(RecipeKit kit) {
        kit.shapeless("keg", RecipeCategory.MISC, BrewItems.KEG, 1)
                .input(StorageItems.THIN_BARREL, Items.IRON_NUGGET)
                .offer();
        kit.shaped("mulberry_keg", RecipeCategory.MISC, keg(BrewItems.KEG, Dorwinion.MULBERRY))
                .pattern("VSV", "VNV", "VSV")
                .key('V', WoodBlockSetRegistryME.MULBERRY_SET.planksBlocks.verticalSlab())
                .key('S', WoodBlockSetRegistryME.MULBERRY_SET.planksBlocks.slab())
                .key('N', Items.IRON_NUGGET)
                .offer();
        kit.shaped("walnut_keg", RecipeCategory.MISC, keg(BrewItems.KEG, Dorwinion.WALNUT))
                .pattern("VSV", "VNV", "VSV")
                .key('V', WoodBlockSetRegistryME.WALNUT_SET.planksBlocks.verticalSlab())
                .key('S', WoodBlockSetRegistryME.WALNUT_SET.planksBlocks.slab())
                .key('N', Items.IRON_NUGGET)
                .offer();
        kit.shaped("big_keg", RecipeCategory.MISC, BrewItems.BIG_KEG, 1)
                .pattern("KKK", "KKK", "RRR")
                .key('K', kit.without(BrewItems.KEG, Dorwinion.KEG_WOOD), BrewItems.KEG)
                .key('R', kit.part(ResourceItemsME.LARGE_ROD, "steel"), ResourceItemsME.LARGE_ROD)
                .offer();
        kit.shaped("mulberry_big_keg", RecipeCategory.MISC, keg(BrewItems.BIG_KEG, Dorwinion.MULBERRY))
                .pattern("KKK", "KKK", "RRR")
                .key('K', kit.with(BrewItems.KEG, Dorwinion.KEG_WOOD, Dorwinion.MULBERRY), BrewItems.KEG)
                .key('R', kit.part(ResourceItemsME.LARGE_ROD, "steel"), ResourceItemsME.LARGE_ROD)
                .offer();
        kit.shaped("walnut_big_keg", RecipeCategory.MISC, keg(BrewItems.BIG_KEG, Dorwinion.WALNUT))
                .pattern("KKK", "KKK", "RRR")
                .key('K', kit.with(BrewItems.KEG, Dorwinion.KEG_WOOD, Dorwinion.WALNUT), BrewItems.KEG)
                .key('R', kit.part(ResourceItemsME.LARGE_ROD, "steel"), ResourceItemsME.LARGE_ROD)
                .offer();
    }

    // Cups, tankards and bottles to drink from.
    private static void vessels(RecipeKit kit) {
        kit.shapeless("ceramic_cup", RecipeCategory.MISC, BrewItems.CERAMIC_CUP, 1)
                .input(Items.BRICK, Items.CLAY_BALL)
                .offer();
        kit.shaped("copper_cup", RecipeCategory.MISC, BrewItems.COPPER_CUP, 1)
                .pattern("C C", " C ")
                .key('C', Items.COPPER_INGOT)
                .offer();
        kit.shapeless("decanter", RecipeCategory.MISC, BrewItems.DECANTER, 1)
                .input(Items.GLASS_BOTTLE, Items.GLASS_BOTTLE)
                .offer();
        kit.shaped("gold_cup", RecipeCategory.MISC, BrewItems.GOLD_CUP, 1)
                .pattern("C C", " C ")
                .key('C', Items.GOLD_INGOT)
                .offer();
        kit.shaped("iron_tankard", RecipeCategory.MISC, BrewItems.IRON_TANKARD, 1)
                .pattern("N N", "NNN")
                .key('N', Items.IRON_NUGGET)
                .offer();
        kit.shapeless("rope_tankard", RecipeCategory.MISC, BrewItems.ROPE_TANKARD, 1)
                .input(BrewItems.WOODEN_TANKARD, Items.STRING)
                .offer();
        kit.shaped("silver_cup", RecipeCategory.MISC, BrewItems.SILVER_CUP, 1)
                .pattern("C C", " C ")
                .key('C', ResourceItemsME.SILVER_INGOT)
                .offer();
        kit.shapeless("wide_bottle", RecipeCategory.MISC, BrewItems.WIDE_BOTTLE, 1)
                .input(Items.GLASS_BOTTLE, Items.GLASS_BOTTLE)
                .offer();
        kit.shapeless("wine_bottle", RecipeCategory.MISC, BrewItems.WINE_BOTTLE, 1)
                .input(Items.GLASS_BOTTLE, Items.GREEN_DYE)
                .offer();
        kit.shapeless("wine_glass", RecipeCategory.MISC, BrewItems.WINE_GLASS, 1)
                .input(Items.GLASS_BOTTLE, Items.GLASS_PANE)
                .offer();
        kit.shapeless("wooden_cup", RecipeCategory.MISC, BrewItems.WOODEN_CUP, 1)
                .input(Items.BOWL, Items.STICK)
                .offer();
        kit.shapeless("wooden_tankard", RecipeCategory.MISC, BrewItems.WOODEN_TANKARD, 1)
                .input(Items.BOWL, Items.STICK)
                .input(ItemTags.PLANKS)
                .offer();
    }

    // The kitchen's tools and stations.
    private static void kitchen(RecipeKit kit) {
        kit.shaped("crockpot", RecipeCategory.MISC, CookingBlocks.CROCKPOT, 1)
                .pattern("I I", "III")
                .key('I', Items.IRON_INGOT)
                .offer();
        kit.shaped("butter_churn", RecipeCategory.MISC, DrinkIngredients.BUTTER_CHURN.asItem(), 1)
                .pattern(" S ", "P P", "PPP")
                .key('S', Items.STICK)
                .key('P', ItemTags.PLANKS)
                .offer();
        kit.shaped("drying_rack", RecipeCategory.MISC, HerbBlocks.DRYING_RACK.asItem(), 1)
                .pattern("SsS", "S S")
                .key('S', Items.STICK)
                .key('s', Items.STRING)
                .offer();
        kit.shaped("mortar_and_pestle", RecipeCategory.MISC, Remedies.MORTAR_ITEM, 1)
                .pattern(" T ", "S S", " S ")
                .key('T', Items.STICK)
                .key('S', Items.STONE)
                .offer();
        kit.shaped("roasting_spit", RecipeCategory.MISC, CookingBlocks.ROASTING_SPIT.asItem(), 1)
                .pattern("  I", "S S", "CCC")
                .key('I', Items.IRON_INGOT)
                .key('S', Items.STICK)
                .key('C', Items.COBBLESTONE)
                .offer();
    }

    // Foods cooked in a furnace, smoker or over a campfire, and the special recipes of the kitchen.
    private static void cookedFoods(RecipeKit kit) {
        kit.cookedFood(CookingItems.RAW_CRAB_CLAW, CookingItems.COOKED_CRAB_CLAW);
        kit.cookedFood(CookingItems.RAW_POULTRY_LEG, CookingItems.COOKED_POULTRY_LEG);
        kit.cookedFood(CookingItems.RAW_POULTRY_NIBBLES, CookingItems.COOKED_POULTRY_NIBBLES);
        kit.cookedFood(BerryItems.RAW_BACON, BerryItems.COOKED_BACON);
        kit.cookedFood(PlantationItems.GREEN_COFFEE_BEANS, PlantationItems.ROASTED_COFFEE_BEANS);
        kit.cookedFood("boiled_egg_from_duck_egg", ItemsWT.DUCK_EGG, FoodItemsME.BOILED_EGG);
        kit.cookedFood("boiled_egg_from_goose_egg", ItemsWT.GOOSE_EGG, FoodItemsME.BOILED_EGG);
        kit.special("poultice", new PoulticeRecipe(CraftingRecipeCategory.MISC));
        kit.special("salting", new SaltingRecipe(CraftingRecipeCategory.MISC));
    }

    // a keg of one wood, which keeps that wood when placed
    private static ItemStack keg(Item keg, Identifier wood) {
        ItemStack stack = new ItemStack(keg);
        stack.set(Dorwinion.KEG_WOOD, wood);
        return stack;
    }
}

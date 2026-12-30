package net.sevenstars.middleearth.features.cooking.datagen;

import net.minecraft.item.Item;
import net.minecraft.item.ItemConvertible;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.recipe.Ingredient;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.Identifier;

import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.block.registration.NatureBlockRegistryME;
import net.sevenstars.middleearth.datageneration.providers.recipes.RecipeKit;
import net.sevenstars.middleearth.features.cooking.CookingItems;
import net.sevenstars.middleearth.features.cooking.barley.BarleyItems;
import net.sevenstars.middleearth.features.cooking.berry.BerryItems;
import net.sevenstars.middleearth.features.cooking.brew.BrewContents;
import net.sevenstars.middleearth.features.cooking.brew.BrewItems;
import net.sevenstars.middleearth.features.cooking.brew.Dorwinion;
import net.sevenstars.middleearth.features.cooking.caraway.CarawayItems;
import net.sevenstars.middleearth.features.cooking.cheese.Cheese;
import net.sevenstars.middleearth.features.cooking.herb.Herb;
import net.sevenstars.middleearth.features.cooking.herb.HerbItems;
import net.sevenstars.middleearth.features.cooking.lembas.LembasItems;
import net.sevenstars.middleearth.features.cooking.orchard.OrchardItems;
import net.sevenstars.middleearth.features.cooking.plantation.PlantationItems;
import net.sevenstars.middleearth.features.curing.SaltingRecipe;
import net.sevenstars.middleearth.features.dishes.DishIngredients;
import net.sevenstars.middleearth.features.dishes.Dishes;
import net.sevenstars.middleearth.features.drinks.DrinkIngredients;
import net.sevenstars.middleearth.features.farming.FarmingItems;
import net.sevenstars.middleearth.features.farming.stake.StakedCrops;
import net.sevenstars.middleearth.features.wildlife.EastBrews;
import net.sevenstars.middleearth.features.wildlife.EastPlants;
import net.sevenstars.middleearth.item.DataComponentTypesME;
import net.sevenstars.middleearth.item.FoodItemsME;

/**
 * Datagen: the crockpot's recipes. Brew bases come out as a base bottle holding the brew, cheese curds as a curd
 * holding the cheese; a recipe may cook in a liquid (milk or a finished brew) and may need a full pot of it.
 */
public final class CrockpotRecipeContent {
    // item tags the pot dishes take, gathered by the item tag files
    private static final TagKey<Item> COOKED_FISH = tag("cooked_fish");
    private static final TagKey<Item> COOKED_MEAT = tag("cooked_meat");
    private static final TagKey<Item> RAW_FISH = tag("raw_fish");

    private CrockpotRecipeContent() {
    }

    public static void generate(RecipeKit kit) {
        ales(kit);
        wines(kit);
        spirits(kit);
        juices(kit);
        teas(kit);
        infusions(kit);
        fromBrews(kit);
        cheeses(kit);
        preserves(kit);
        dishes(kit);
    }

    // Ales, beers and the orc draught, from malt, grain and hops.
    private static void ales(RecipeKit kit) {
        base(kit, "ale_base_from_crockpot", "ale").input(Items.WHEAT, Items.WHEAT, StakedCrops.HOPS).offer();
        base(kit, "bree_beer_base_from_crockpot", "bree_beer")
                .input(BarleyItems.MALT, BarleyItems.MALT, StakedCrops.HOPS).offer();
        base(kit, "fireweed_ale_base_from_crockpot", "fireweed_ale")
                .input(BarleyItems.SMOKED_MALT, BarleyItems.SMOKED_MALT, EastPlants.FIREWEED).offer();
        base(kit, "millet_beer_base_from_crockpot", "millet_beer")
                .input(DrinkIngredients.MILLET, DrinkIngredients.MILLET, DrinkIngredients.MILLET).offer();
        base(kit, "orc_draught_base_from_crockpot", "orc_draught")
                .input(Items.ROTTEN_FLESH, FoodItemsME.TOUGH_BERRIES, FoodItemsME.MAGGOTY_BREAD).offer();
        base(kit, "porter_base_from_crockpot", "porter")
                .input(BarleyItems.SMOKED_MALT, BarleyItems.BARLEY, StakedCrops.HOPS).offer();
        base(kit, "rohan_ale_base_from_crockpot", "rohan_ale")
                .input(BarleyItems.MALT, BarleyItems.SMOKED_MALT, StakedCrops.HOPS).offer();
        base(kit, "shire_ale_base_from_crockpot", "shire_ale")
                .input(BarleyItems.MALT, StakedCrops.HOPS, Items.HONEY_BOTTLE).offer();
        base(kit, "small_beer_base_from_crockpot", "small_beer").input(BarleyItems.MALT, StakedCrops.HOPS).offer();
        base(kit, "stout_base_from_crockpot", "stout")
                .input(BarleyItems.SMOKED_MALT, BarleyItems.SMOKED_MALT, StakedCrops.HOPS).offer();
    }

    // Wines, ciders, perry and meads, from fruit, grapes and honey.
    private static void wines(RecipeKit kit) {
        base(kit, "blackberry_cider_base_from_crockpot", "blackberry_cider")
                .input(BerryItems.BLACKBERRIES, BerryItems.BLACKBERRIES, BerryItems.BLACKBERRIES, Items.HONEY_BOTTLE)
                .offer();
        base(kit, "blackberry_wine_base_from_crockpot", "blackberry_wine")
                .input(BerryItems.BLACKBERRIES, BerryItems.BLACKBERRIES, BerryItems.BLACKBERRIES, Items.SUGAR).offer();
        base(kit, "blueberry_cider_base_from_crockpot", "blueberry_cider")
                .input(BerryItems.BLUEBERRIES, BerryItems.BLUEBERRIES, BerryItems.BLUEBERRIES, Items.HONEY_BOTTLE)
                .offer();
        base(kit, "blueberry_wine_base_from_crockpot", "blueberry_wine")
                .input(BerryItems.BLUEBERRIES, BerryItems.BLUEBERRIES, BerryItems.BLUEBERRIES, Items.SUGAR).offer();
        base(kit, "cherry_cider_base_from_crockpot", "cherry_cider")
                .input(OrchardItems.CHERRIES, OrchardItems.CHERRIES, OrchardItems.CHERRIES, Items.HONEY_BOTTLE).offer();
        base(kit, "cider_base_from_crockpot", "cider")
                .input(Items.APPLE, Items.APPLE, Items.APPLE, Items.SUGAR).offer();
        base(kit, "date_wine_base_from_crockpot", "date_wine")
                .input(OrchardItems.DATES, OrchardItems.DATES, OrchardItems.DATES, Items.SUGAR).offer();
        base(kit, "dorwinion_wine_base_from_crockpot", "dorwinion_wine")
                .input(BrewItems.RED_GRAPES, BrewItems.RED_GRAPES, OrchardItems.MULBERRIES, Items.HONEY_BOTTLE).offer();
        base(kit, "east/beorns_mead_base_from_crockpot", "beorns_mead")
                .input(Items.HONEY_BOTTLE, Items.HONEY_BOTTLE, EastPlants.MEADOWSWEET, Items.WHEAT).offer();
        base(kit, "east/rose_hip_wine_base_from_crockpot", "rose_hip_wine")
                .input(EastPlants.ROSE_HIPS, EastPlants.ROSE_HIPS, EastPlants.ROSE_HIPS, Items.SUGAR).offer();
        base(kit, "mead_base_from_crockpot", "mead").input(Items.HONEY_BOTTLE, Items.HONEY_BOTTLE, Items.WHEAT).offer();
        base(kit, "perry_base_from_crockpot", "perry")
                .input(OrchardItems.PEAR, OrchardItems.PEAR, OrchardItems.PEAR, Items.HONEY_BOTTLE).offer();
        base(kit, "plum_cider_base_from_crockpot", "plum_cider")
                .input(OrchardItems.PLUM, OrchardItems.PLUM, OrchardItems.PLUM, Items.HONEY_BOTTLE).offer();
        base(kit, "raspberry_cider_base_from_crockpot", "raspberry_cider")
                .input(BerryItems.RASPBERRIES, BerryItems.RASPBERRIES, BerryItems.RASPBERRIES, Items.HONEY_BOTTLE)
                .offer();
        base(kit, "raspberry_wine_base_from_crockpot", "raspberry_wine")
                .input(BerryItems.RASPBERRIES, BerryItems.RASPBERRIES, BerryItems.RASPBERRIES, Items.SUGAR).offer();
        base(kit, "red_wine_base_from_crockpot", "red_wine")
                .input(BrewItems.RED_GRAPES, BrewItems.RED_GRAPES, BrewItems.RED_GRAPES, Items.SUGAR).offer();
        base(kit, "rowan_wine_base_from_crockpot", "rowan_wine")
                .input(HerbItems.FRESH.get(Herb.ROWAN_BERRIES), HerbItems.FRESH.get(Herb.ROWAN_BERRIES),
                        HerbItems.FRESH.get(Herb.ROWAN_BERRIES), Items.SUGAR).offer();
        base(kit, "strawberry_cider_base_from_crockpot", "strawberry_cider")
                .input(FoodItemsME.STRAWBERRIES, FoodItemsME.STRAWBERRIES, FoodItemsME.STRAWBERRIES, Items.HONEY_BOTTLE)
                .offer();
        base(kit, "white_wine_base_from_crockpot", "white_wine")
                .input(BrewItems.WHITE_GRAPES, BrewItems.WHITE_GRAPES, BrewItems.WHITE_GRAPES, Items.SUGAR).offer();
    }

    // Spirit bases, from grain, cane and roots.
    private static void spirits(RecipeKit kit) {
        base(kit, "cane_rum_base_from_crockpot", "cane_rum")
                .input(Items.SUGAR_CANE, Items.SUGAR_CANE, Items.SUGAR_CANE, Items.SUGAR).offer();
        base(kit, "caraway_spirit_base_from_crockpot", "caraway_spirit")
                .input(Items.WHEAT, Items.WHEAT, CarawayItems.CARAWAY_SEEDS, Items.SUGAR).offer();
        base(kit, "malt_whisky_base_from_crockpot", "malt_whisky")
                .input(BarleyItems.MALT, BarleyItems.MALT, BarleyItems.BARLEY, Items.SUGAR).offer();
        base(kit, "millet_spirit_base_from_crockpot", "millet_spirit")
                .input(DrinkIngredients.MILLET, DrinkIngredients.MILLET, DrinkIngredients.MILLET, Items.SUGAR).offer();
        base(kit, "potato_spirit_base_from_crockpot", "potato_spirit")
                .input(Items.POTATO, Items.POTATO, Items.POTATO, Items.SUGAR).offer();
    }

    // Fruit juices, which need a full pot.
    private static void juices(RecipeKit kit) {
        base(kit, "apple_juice_from_crockpot", "apple_juice")
                .input(Items.APPLE, Items.APPLE, Items.APPLE).fullPot().offer();
        base(kit, "blackberry_juice_from_crockpot", "blackberry_juice")
                .input(BerryItems.BLACKBERRIES, BerryItems.BLACKBERRIES, BerryItems.BLACKBERRIES).fullPot().offer();
        base(kit, "blueberry_juice_from_crockpot", "blueberry_juice")
                .input(BerryItems.BLUEBERRIES, BerryItems.BLUEBERRIES, BerryItems.BLUEBERRIES).fullPot().offer();
        base(kit, "east/sea_buckthorn_juice_from_crockpot", "sea_buckthorn_juice")
                .input(EastPlants.SEA_BUCKTHORN_BERRIES, EastPlants.SEA_BUCKTHORN_BERRIES,
                        EastPlants.SEA_BUCKTHORN_BERRIES).fullPot().offer();
        base(kit, "mulberry_juice_from_crockpot", "mulberry_juice")
                .input(OrchardItems.MULBERRIES, OrchardItems.MULBERRIES, OrchardItems.MULBERRIES).fullPot().offer();
        base(kit, "raspberry_juice_from_crockpot", "raspberry_juice")
                .input(BerryItems.RASPBERRIES, BerryItems.RASPBERRIES, BerryItems.RASPBERRIES).fullPot().offer();
        base(kit, "red_grape_juice_from_crockpot", "red_grape_juice")
                .input(BrewItems.RED_GRAPES, BrewItems.RED_GRAPES, BrewItems.RED_GRAPES).fullPot().offer();
        base(kit, "strawberry_juice_from_crockpot", "strawberry_juice")
                .input(FoodItemsME.STRAWBERRIES, FoodItemsME.STRAWBERRIES, FoodItemsME.STRAWBERRIES).fullPot().offer();
        base(kit, "white_grape_juice_from_crockpot", "white_grape_juice")
                .input(BrewItems.WHITE_GRAPES, BrewItems.WHITE_GRAPES, BrewItems.WHITE_GRAPES).fullPot().offer();
    }

    // Teas, from leaves and dried herbs; each needs a full pot.
    private static void teas(RecipeKit kit) {
        base(kit, "black_tea_from_crockpot", "black_tea")
                .input(PlantationItems.BLACK_TEA_LEAVES, PlantationItems.BLACK_TEA_LEAVES).fullPot().offer();
        base(kit, "chamomile_tea_from_crockpot", "chamomile_tea")
                .input(HerbItems.DRIED.get(Herb.CHAMOMILE), HerbItems.DRIED.get(Herb.CHAMOMILE), Items.HONEY_BOTTLE)
                .fullPot().offer();
        base(kit, "dandelion_tea_from_crockpot", "dandelion_tea")
                .input(Items.DANDELION, Items.DANDELION, Items.HONEY_BOTTLE).fullPot().offer();
        base(kit, "east/rose_hip_tea_from_crockpot", "rose_hip_tea")
                .input(EastPlants.ROSE_HIPS, EastPlants.ROSE_HIPS, Items.HONEY_BOTTLE).fullPot().offer();
        base(kit, "elanor_tea_from_crockpot", "elanor_tea")
                .input(NatureBlockRegistryME.ELANOR, Items.SWEET_BERRIES, Items.SUGAR).fullPot().offer();
        base(kit, "ginger_tea_from_crockpot", "ginger_tea")
                .input(CookingItems.GINGER, Items.HONEY_BOTTLE, Items.SUGAR).fullPot().offer();
        base(kit, "green_tea_from_crockpot", "green_tea")
                .input(PlantationItems.GREEN_TEA_LEAVES, PlantationItems.GREEN_TEA_LEAVES).fullPot().offer();
        base(kit, "honeyed_green_tea_from_crockpot", "honeyed_green_tea")
                .input(PlantationItems.GREEN_TEA_LEAVES, PlantationItems.GREEN_TEA_LEAVES, Items.HONEY_BOTTLE).fullPot()
                .offer();
        base(kit, "lavender_tea_from_crockpot", "lavender_tea")
                .input(anyLavender()).input(anyLavender()).input(Items.HONEY_BOTTLE).fullPot().offer();
        base(kit, "milky_black_tea_from_crockpot", "milky_black_tea")
                .input(PlantationItems.BLACK_TEA_LEAVES, PlantationItems.BLACK_TEA_LEAVES).liquid(Cheese.MILK).fullPot()
                .offer();
        base(kit, "mint_tea_from_crockpot", "mint_tea")
                .input(HerbItems.DRIED.get(Herb.MINT), HerbItems.DRIED.get(Herb.MINT), Items.HONEY_BOTTLE).fullPot()
                .offer();
        base(kit, "nettle_tea_from_crockpot", "nettle_tea")
                .input(NatureBlockRegistryME.NETTLES, NatureBlockRegistryME.NETTLES, Items.HONEY_BOTTLE).fullPot()
                .offer();
        base(kit, "simbelmyne_tea_from_crockpot", "simbelmyne_tea")
                .input(NatureBlockRegistryME.SIMBELMYNE, NatureBlockRegistryME.SIMBELMYNE, Items.SUGAR).fullPot()
                .offer();
    }

    // Coffees, cordials, syrups and draughts; each needs a full pot.
    private static void infusions(RecipeKit kit) {
        base(kit, "athelas_tincture_from_crockpot", "athelas_tincture")
                .input(NatureBlockRegistryME.ATHELAS, NatureBlockRegistryME.ATHELAS, Items.HONEY_BOTTLE).fullPot()
                .offer();
        base(kit, "cardamom_coffee_from_crockpot", "cardamom_coffee")
                .input(PlantationItems.ROASTED_COFFEE_BEANS, PlantationItems.ROASTED_COFFEE_BEANS,
                        DrinkIngredients.CARDAMOM_PODS).fullPot().offer();
        base(kit, "coffee_from_crockpot", "coffee")
                .input(PlantationItems.ROASTED_COFFEE_BEANS, PlantationItems.ROASTED_COFFEE_BEANS).fullPot().offer();
        base(kit, "elderberry_syrup_from_crockpot", "elderberry_syrup")
                .input(DrinkIngredients.ELDERBERRIES, DrinkIngredients.ELDERBERRIES, Items.HONEY_BOTTLE).fullPot()
                .offer();
        base(kit, "elderflower_cordial_from_crockpot", "elderflower_cordial")
                .input(DrinkIngredients.ELDERFLOWERS, DrinkIngredients.ELDERFLOWERS, Items.SUGAR).fullPot().offer();
        base(kit, "honeyed_coffee_from_crockpot", "honeyed_coffee")
                .input(PlantationItems.ROASTED_COFFEE_BEANS, PlantationItems.ROASTED_COFFEE_BEANS, Items.HONEY_BOTTLE)
                .fullPot().offer();
        base(kit, "hot_chocolate_from_crockpot", "hot_chocolate")
                .input(Items.COCOA_BEANS, Items.COCOA_BEANS, Items.SUGAR).fullPot().offer();
        base(kit, "milky_coffee_from_crockpot", "milky_coffee")
                .input(PlantationItems.ROASTED_COFFEE_BEANS, PlantationItems.ROASTED_COFFEE_BEANS).liquid(Cheese.MILK)
                .fullPot().offer();
        base(kit, "miruvor_from_crockpot", "miruvor")
                .input(Items.HONEY_BOTTLE, NatureBlockRegistryME.ATHELAS, Items.SUGAR).fullPot().offer();
        base(kit, "niphredil_draught_from_crockpot", "niphredil_draught")
                .input(NatureBlockRegistryME.NIPHREDIL, Items.GLOW_BERRIES, Items.HONEY_BOTTLE).fullPot().offer();
    }

    // Brews cooked from another brew, such as brandies, mulled wine and spiced mead.
    private static void fromBrews(RecipeKit kit) {
        base(kit, "apple_brandy_base_from_cider", "apple_brandy")
                .input(Items.SUGAR).liquid(brewId("cider")).fullPot().offer();
        base(kit, "cherry_brandy_base_from_cherry_cider", "cherry_brandy")
                .input(Items.SUGAR).liquid(brewId("cherry_cider")).fullPot().offer();
        base(kit, "date_spirit_base_from_date_wine", "date_spirit")
                .input(Items.SUGAR).liquid(brewId("date_wine")).fullPot().offer();
        base(kit, "dorwinion_spiced_wine_from_dorwinion_wine", "dorwinion_spiced_wine")
                .input(EastPlants.WORMWOOD, EastPlants.WORMWOOD, Items.HONEY_BOTTLE).liquid(Dorwinion.VINTAGE).fullPot()
                .offer();
        base(kit, "east/dorwinion_spiced_wine_from_crockpot", "dorwinion_spiced_wine")
                .input(EastPlants.WORMWOOD, EastPlants.WORMWOOD, Items.HONEY_BOTTLE).liquid(Dorwinion.STYLE).fullPot()
                .offer();
        base(kit, "grape_brandy_base_from_red_wine", "grape_brandy")
                .input(Items.SUGAR).liquid(brewId("red_wine")).fullPot().offer();
        base(kit, "grape_brandy_base_from_white_wine", "grape_brandy")
                .input(Items.SUGAR).liquid(brewId("white_wine")).fullPot().offer();
        base(kit, "hot_cider_from_crockpot", "hot_cider")
                .input(CookingItems.CINNAMON, Items.APPLE, Items.SUGAR).liquid(brewId("cider")).fullPot().offer();
        base(kit, "juniper_mead_from_crockpot", "juniper_mead")
                .input(HerbItems.FRESH.get(Herb.JUNIPER_BERRIES), HerbItems.FRESH.get(Herb.JUNIPER_BERRIES),
                        Items.HONEY_BOTTLE).liquid(brewId("mead")).fullPot().offer();
        base(kit, "mulled_wine_from_blackberry_wine", "mulled_wine")
                .input(CookingItems.CINNAMON, CookingItems.CLOVES, Items.APPLE).liquid(brewId("blackberry_wine"))
                .fullPot().offer();
        base(kit, "mulled_wine_from_blueberry_wine", "mulled_wine")
                .input(CookingItems.CINNAMON, CookingItems.CLOVES, Items.APPLE).liquid(brewId("blueberry_wine"))
                .fullPot().offer();
        base(kit, "mulled_wine_from_crockpot", "mulled_wine")
                .input(CookingItems.CINNAMON, CookingItems.CLOVES, Items.APPLE).liquid(brewId("red_wine")).fullPot()
                .offer();
        base(kit, "mulled_wine_from_dorwinion_style_wine", "mulled_wine")
                .input(CookingItems.CINNAMON, CookingItems.CLOVES, Items.APPLE).liquid(Dorwinion.STYLE).fullPot()
                .offer();
        base(kit, "mulled_wine_from_dorwinion_wine", "mulled_wine")
                .input(CookingItems.CINNAMON, CookingItems.CLOVES, Items.APPLE).liquid(Dorwinion.VINTAGE).fullPot()
                .offer();
        base(kit, "mulled_wine_from_raspberry_wine", "mulled_wine")
                .input(CookingItems.CINNAMON, CookingItems.CLOVES, Items.APPLE).liquid(brewId("raspberry_wine"))
                .fullPot().offer();
        base(kit, "mulled_wine_from_rose_hip_wine", "mulled_wine")
                .input(CookingItems.CINNAMON, CookingItems.CLOVES, Items.APPLE).liquid(brewId("rose_hip_wine"))
                .fullPot().offer();
        base(kit, "myrtle_wine_from_crockpot", "myrtle_wine")
                .input(BerryItems.MYRTLE_BERRIES, BerryItems.MYRTLE_BERRIES, Items.HONEY_BOTTLE)
                .liquid(brewId("red_wine")).fullPot().offer();
        base(kit, "pear_brandy_base_from_perry", "pear_brandy")
                .input(Items.SUGAR).liquid(brewId("perry")).fullPot().offer();
        base(kit, "plum_brandy_base_from_plum_cider", "plum_brandy")
                .input(Items.SUGAR).liquid(brewId("plum_cider")).fullPot().offer();
        base(kit, "spiced_mead_from_beorns_mead", "spiced_mead")
                .input(CookingItems.NUTMEG, CookingItems.CLOVES, Items.HONEY_BOTTLE).liquid(brewId("beorns_mead"))
                .fullPot().offer();
        base(kit, "spiced_mead_from_crockpot", "spiced_mead")
                .input(CookingItems.NUTMEG, CookingItems.CLOVES, Items.HONEY_BOTTLE).liquid(brewId("mead")).fullPot()
                .offer();
    }

    // Cheese curds, set from a full pot of milk.
    private static void cheeses(RecipeKit kit) {
        curd(kit, "dwarven_cheese_curd_from_crockpot", "dwarven_cheese")
                .input(SaltingRecipe.SALT).input(Items.CHARCOAL).liquid(Cheese.MILK).fullPot().offer();
        curd(kit, "elven_cheese_curd_from_crockpot", "elven_cheese")
                .input(SaltingRecipe.SALT).input(Items.HONEY_BOTTLE, HerbItems.FRESH.get(Herb.MARJORAM))
                .liquid(Cheese.MILK).fullPot().offer();
        curd(kit, "farmhouse_cheese_curd_from_crockpot", "farmhouse_cheese")
                .input(SaltingRecipe.SALT).liquid(Cheese.MILK).fullPot().offer();
        curd(kit, "gondor_cheese_curd_from_crockpot", "gondor_cheese")
                .input(SaltingRecipe.SALT).input(HerbItems.FRESH.get(Herb.THYME), HerbItems.FRESH.get(Herb.SAGE))
                .liquid(Cheese.MILK).fullPot().offer();
        curd(kit, "hard_cheese_curd_from_crockpot", "hard_cheese")
                .input(SaltingRecipe.SALT).input(Items.WHEAT).liquid(Cheese.MILK).fullPot().offer();
        curd(kit, "shire_cheese_curd_from_crockpot", "shire_cheese")
                .input(SaltingRecipe.SALT).input(CarawayItems.CARAWAY_SEEDS).liquid(Cheese.MILK).fullPot().offer();
    }

    // Jams, pickles, oils and cured olives.
    private static void preserves(RecipeKit kit) {
        pot(kit, "blackberry_jam_from_crockpot", BerryItems.BLACKBERRY_JAM)
                .input(BerryItems.BLACKBERRIES, BerryItems.BLACKBERRIES, Items.SUGAR).offer();
        pot(kit, "blueberry_jam_from_crockpot", BerryItems.BLUEBERRY_JAM)
                .input(BerryItems.BLUEBERRIES, BerryItems.BLUEBERRIES, Items.SUGAR).offer();
        pot(kit, "clotted_cream_from_crockpot", DishIngredients.CLOTTED_CREAM)
                .input(DrinkIngredients.CREAM, DrinkIngredients.CREAM).offer();
        pot(kit, "cured_olives_from_crockpot", OrchardItems.CURED_OLIVES)
                .input(OrchardItems.OLIVES, OrchardItems.OLIVES, OrchardItems.OLIVES).input(SaltingRecipe.SALT).offer();
        pot(kit, "east/pickled_samphire_from_crockpot", EastBrews.PICKLED_SAMPHIRE)
                .input(EastPlants.SAMPHIRE, EastPlants.SAMPHIRE, EastPlants.SAMPHIRE).input(SaltingRecipe.SALT).offer();
        pot(kit, "east/sea_buckthorn_jam_from_crockpot", EastBrews.SEA_BUCKTHORN_JAM)
                .input(EastPlants.SEA_BUCKTHORN_BERRIES, EastPlants.SEA_BUCKTHORN_BERRIES, Items.SUGAR).offer();
        pot(kit, "olive_oil_from_crockpot", OrchardItems.OLIVE_OIL)
                .input(OrchardItems.OLIVES, OrchardItems.OLIVES, OrchardItems.OLIVES, OrchardItems.OLIVES).offer();
        pot(kit, "pickles_from_crockpot", DishIngredients.PICKLES)
                .input(FoodItemsME.CUCUMBER, FoodItemsME.CUCUMBER, FoodItemsME.CUCUMBER).input(SaltingRecipe.SALT)
                .offer();
        pot(kit, "raspberry_jam_from_crockpot", BerryItems.RASPBERRY_JAM)
                .input(BerryItems.RASPBERRIES, BerryItems.RASPBERRIES, Items.SUGAR).offer();
        pot(kit, "rowan_jelly_from_crockpot", BerryItems.ROWAN_JELLY)
                .input(HerbItems.FRESH.get(Herb.ROWAN_BERRIES), HerbItems.FRESH.get(Herb.ROWAN_BERRIES), Items.APPLE,
                        Items.SUGAR).offer();
        pot(kit, "truffle_oil_from_crockpot", HerbItems.TRUFFLE_OIL, 2)
                .input(HerbItems.TRUFFLE, OrchardItems.OLIVE_OIL, OrchardItems.OLIVE_OIL).offer();
    }

    // Soups, stews and pot dishes.
    private static void dishes(RecipeKit kit) {
        pot(kit, "boiled_taters_from_crockpot", Dishes.BOILED_TATERS)
                .input(Items.POTATO, Items.POTATO, Items.POTATO).input(SaltingRecipe.SALT).offer();
        pot(kit, "fish_stew_from_crockpot", FoodItemsME.FISH_STEW)
                .input(COOKED_FISH).input(Items.POTATO, FoodItemsME.TOMATO).offer();
        pot(kit, "fried_fish_from_crockpot", OrchardItems.FRIED_FISH)
                .input(OrchardItems.FLOUR).input(CookingTagContent.EGGS).input(RAW_FISH).input(OrchardItems.OLIVE_OIL)
                .offer();
        pot(kit, "meat_bowl_from_crockpot", FoodItemsME.MEAT_BOWL)
                .input(COOKED_MEAT).input(COOKED_MEAT).input(Items.BAKED_POTATO, Items.CARROT).offer();
        pot(kit, "millet_porridge_from_crockpot", Dishes.MILLET_PORRIDGE)
                .input(DrinkIngredients.MILLET, DrinkIngredients.MILLET, DrinkIngredients.CREAM).offer();
        pot(kit, "mushrooms_and_bacon_from_crockpot", BerryItems.MUSHROOMS_AND_BACON)
                .input(NatureBlockRegistryME.WHITE_MUSHROOM, NatureBlockRegistryME.WHITE_MUSHROOM, BerryItems.RAW_BACON)
                .offer();
        pot(kit, "spiced_lamb_from_crockpot", Dishes.SPICED_LAMB)
                .input(Items.MUTTON, DrinkIngredients.CARDAMOM_PODS, FarmingItems.ONION, OrchardItems.FLOUR).offer();
        pot(kit, "stewed_coney_from_crockpot", HerbItems.STEWED_CONEY)
                .input(Items.RABBIT, Items.RABBIT).input(HerbItems.HERBS).offer();
        pot(kit, "unwrapped_lembas_from_crockpot", LembasItems.UNWRAPPED_LEMBAS)
                .input(LembasItems.LEMBAS_GRAIN, LembasItems.LEMBAS_GRAIN, LembasItems.LEMBAS_GRAIN).offer();
        pot(kit, "vegetable_soup_from_crockpot", FoodItemsME.VEGETABLE_SOUP)
                .input(Items.CARROT, Items.POTATO, FoodItemsME.TOMATO, FoodItemsME.BELL_PEPPER).offer();
    }

    private static PotRecipe pot(RecipeKit kit, String id, ItemConvertible output) {
        return new PotRecipe(kit, id, new ItemStack(output));
    }

    private static PotRecipe pot(RecipeKit kit, String id, ItemConvertible output, int count) {
        return new PotRecipe(kit, id, new ItemStack(output, count));
    }

    // a brew base: a base bottle holding the named brew, aged and drawn later
    private static PotRecipe base(RecipeKit kit, String id, String brew) {
        return new PotRecipe(kit, id, holding(BrewItems.BASE_BOTTLE, brew));
    }

    // a cheese curd holding the named cheese, which it ripens into
    private static PotRecipe curd(RecipeKit kit, String id, String cheese) {
        return new PotRecipe(kit, id, holding(Cheese.CURD, cheese));
    }

    private static ItemStack holding(Item holder, String brew) {
        ItemStack stack = new ItemStack(holder);
        stack.set(DataComponentTypesME.BREW, BrewContents.base(brewId(brew)));
        return stack;
    }

    // any of the three lavenders, each counting the same in the pot
    private static Ingredient anyLavender() {
        return Ingredient.ofItems(NatureBlockRegistryME.LAVENDER, NatureBlockRegistryME.BLUE_LAVENDER,
            NatureBlockRegistryME.WHITE_LAVENDER);
    }

    private static Identifier brewId(String brew) {
        return MiddleEarth.id(brew);
    }

    private static TagKey<Item> tag(String path) {
        return TagKey.of(RegistryKeys.ITEM, MiddleEarth.id(path));
    }
}

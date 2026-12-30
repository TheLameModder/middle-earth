package net.sevenstars.middleearth.features.cooking.datagen;

import net.minecraft.data.tag.ProvidedTagBuilder;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.block.registration.NatureBlockRegistryME;
import net.sevenstars.middleearth.common.food.TableEvents;
import net.sevenstars.middleearth.features.cooking.CookingItems;
import net.sevenstars.middleearth.features.cooking.barley.BarleyItems;
import net.sevenstars.middleearth.features.cooking.berry.BerryItems;
import net.sevenstars.middleearth.features.cooking.brew.BrewItems;
import net.sevenstars.middleearth.features.cooking.brew.SetDrinksBlock;
import net.sevenstars.middleearth.features.cooking.caraway.CarawayItems;
import net.sevenstars.middleearth.features.cooking.herb.Herb;
import net.sevenstars.middleearth.features.cooking.herb.HerbItems;
import net.sevenstars.middleearth.features.cooking.lembas.LembasItems;
import net.sevenstars.middleearth.features.cooking.orchard.OrchardItems;
import net.sevenstars.middleearth.features.cooking.plantation.PlantationItems;
import net.sevenstars.middleearth.features.cooking.pot.CookPot;
import net.sevenstars.middleearth.features.cooking.salt.SaltBlocks;
import net.sevenstars.middleearth.features.curing.SaltingRecipe;
import net.sevenstars.middleearth.features.dishes.DishIngredients;
import net.sevenstars.middleearth.features.drinks.DrinkIngredients;
import net.sevenstars.middleearth.features.farming.stake.StakedCrops;
import net.sevenstars.middleearth.features.wildlife.EastBrews;
import net.sevenstars.middleearth.features.wildlife.EastPlants;
import net.sevenstars.middleearth.item.FoodItemsME;
import net.sevenstars.of_beasts_and_wild_things.item.ItemsWT;

import java.util.function.Function;

/**
 * The kitchen's item tags, for the item tag provider to write: what the cooking pot takes, the herbs and seasonings,
 * the fruit, nuts, eggs, jams and roasts the dishes name, salt, what may be set on a table, and the drinking vessels.
 * Tags this provider makes are added as checked references; the mushroom tags are still authored, so they are forced.
 */
public final class CookingTagContent {
    public static final TagKey<Item> NUTS = own("nuts");
    public static final TagKey<Item> ORCHARD_FRUIT = own("orchard_fruit");
    public static final TagKey<Item> EGGS = own("eggs");
    public static final TagKey<Item> JAMS = own("jams");
    public static final TagKey<Item> ROASTS = own("roasts");

    private CookingTagContent() {
    }

    /** Fills the kitchen's item tags through the item tag provider's builder. */
    public static void items(Function<TagKey<Item>, ProvidedTagBuilder<Item, Item>> tags) {
        potIngredients(tags.apply(CookPot.INGREDIENTS));
        ProvidedTagBuilder<Item, Item> herbs = tags.apply(HerbItems.HERBS);
        for (Herb herb : Herb.values()) {
            herbs.add(HerbItems.FRESH.get(herb));
            if (herb.dries) herbs.add(HerbItems.DRIED.get(herb));
        }
        tags.apply(HerbItems.SEASONINGS).addTag(HerbItems.HERBS).add(HerbItems.TRUFFLE, HerbItems.TRUFFLE_OIL);
        tags.apply(NUTS).add(OrchardItems.ALMONDS, OrchardItems.WALNUTS);
        tags.apply(ORCHARD_FRUIT).add(Items.APPLE, OrchardItems.PEAR, OrchardItems.PLUM, OrchardItems.CHERRIES,
            OrchardItems.FIG, OrchardItems.APRICOT, OrchardItems.DATES, OrchardItems.MULBERRIES,
            OrchardItems.POMEGRANATE);
        tags.apply(EGGS).add(Items.EGG, ItemsWT.DUCK_EGG, ItemsWT.GOOSE_EGG);
        tags.apply(JAMS).add(BerryItems.RASPBERRY_JAM, BerryItems.BLACKBERRY_JAM, BerryItems.BLUEBERRY_JAM,
            EastBrews.SEA_BUCKTHORN_JAM, BerryItems.ROWAN_JELLY);
        tags.apply(ROASTS).add(Items.COOKED_BEEF, Items.COOKED_MUTTON, Items.COOKED_PORKCHOP, FoodItemsME.COOKED_HORSE,
            CookingItems.COOKED_POULTRY_LEG).addOptional(ItemsWT.COOKED_VENISON);
        tags.apply(SaltingRecipe.SALT).add(CookingItems.SALT, SaltBlocks.PINK_SALT);
        tags.apply(TableEvents.TABLE_FARE).add(Items.HONEYCOMB, DrinkIngredients.BUTTER, DishIngredients.CLOTTED_CREAM);
        tags.apply(SetDrinksBlock.SMALL_VESSELS).add(BrewItems.WOODEN_TANKARD, BrewItems.ROPE_TANKARD,
            BrewItems.IRON_TANKARD, BrewItems.WOODEN_CUP, BrewItems.CERAMIC_CUP, BrewItems.COPPER_CUP,
            BrewItems.SILVER_CUP, BrewItems.GOLD_CUP, BrewItems.WINE_GLASS);
        tags.apply(SetDrinksBlock.LARGE_VESSELS).add(BrewItems.WIDE_BOTTLE, BrewItems.DECANTER);
    }

    private static void potIngredients(ProvidedTagBuilder<Item, Item> pot) {
        pot.forceAddTag(own("mushroom_stew_ingredient")).forceAddTag(own("mushrooms"))
            .add(Items.SUGAR, Items.WHEAT, Items.COCOA_BEANS).addTag(EGGS).add(Items.KELP).addTag(SaltingRecipe.SALT)
            .add(Items.HONEY_BOTTLE, FoodItemsME.TOUGH_BERRIES, NatureBlockRegistryME.ATHELAS.asItem(),
                StakedCrops.HOPS, StakedCrops.GREEN_BEANS, StakedCrops.COOKED_GREEN_BEANS, CookingItems.CINNAMON,
                CookingItems.CLOVES, CookingItems.NUTMEG, CookingItems.GINGER, Items.DANDELION, Items.GLOW_BERRIES,
                Items.SWEET_BERRIES, Items.APPLE, NatureBlockRegistryME.ELANOR.asItem(),
                NatureBlockRegistryME.NIPHREDIL.asItem(), NatureBlockRegistryME.SIMBELMYNE.asItem(),
                NatureBlockRegistryME.LAVENDER.asItem(), NatureBlockRegistryME.BLUE_LAVENDER.asItem(),
                NatureBlockRegistryME.WHITE_LAVENDER.asItem())
            .addTag(HerbItems.SEASONINGS)
            .add(BarleyItems.BARLEY, BarleyItems.MALT, BarleyItems.SMOKED_MALT, OrchardItems.OLIVES,
                OrchardItems.OLIVE_OIL, OrchardItems.FLOUR, LembasItems.LEMBAS_GRAIN, EastPlants.WORMWOOD.asItem(),
                EastPlants.MEADOWSWEET.asItem(), EastPlants.SAMPHIRE.asItem(), CarawayItems.CARAWAY_SEEDS,
                Items.CHARCOAL, PlantationItems.GREEN_TEA_LEAVES, PlantationItems.BLACK_TEA_LEAVES,
                PlantationItems.ROASTED_COFFEE_BEANS, DrinkIngredients.MILLET, DrinkIngredients.CARDAMOM_PODS,
                DrinkIngredients.ELDERFLOWERS, DrinkIngredients.ELDERBERRIES, NatureBlockRegistryME.NETTLES.asItem(),
                DrinkIngredients.CREAM, DishIngredients.OATS, BerryItems.MYRTLE_BERRIES, Items.POTATO,
                Items.SUGAR_CANE);
    }

    private static TagKey<Item> own(String path) {
        return TagKey.of(RegistryKeys.ITEM, MiddleEarth.id(path));
    }
}

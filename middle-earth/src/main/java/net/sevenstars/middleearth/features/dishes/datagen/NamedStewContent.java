package net.sevenstars.middleearth.features.dishes.datagen;

import net.minecraft.item.Items;
import net.minecraft.recipe.Ingredient;
import net.minecraft.registry.Registerable;
import net.minecraft.registry.RegistryKey;

import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.datageneration.providers.dynamic.BootstrapItems;
import net.sevenstars.middleearth.features.cooking.barley.BarleyItems;
import net.sevenstars.middleearth.features.deepcreatures.DeepCreatures;
import net.sevenstars.middleearth.features.dishes.DishIngredients;
import net.sevenstars.middleearth.features.dishes.NamedStew;
import net.sevenstars.middleearth.features.farming.FarmingItems;
import net.sevenstars.middleearth.item.FoodItemsME;
import net.sevenstars.middleearth.utils.ItemTagsME;

import java.util.List;

/**
 * Datagen: the named stews. A stew whose pot held one of each listed need is served under that name; a need
 * that lists several items is met by any of them.
 */
public final class NamedStewContent {
    private NamedStewContent() {
    }

    public static void bootstrap(Registerable<NamedStew> context) {
        stews(context);
    }

    // Every named stew, by its id.
    private static void stews(Registerable<NamedStew> context) {
        stew(context, "cave_fish_and_mushroom_stew", Ingredient.ofItems(DeepCreatures.BLIND_CAVE_FISH_ITEM,
            DeepCreatures.COOKED_BLIND_CAVE_FISH), BootstrapItems.tag(context, ItemTagsME.MUSHROOMS));
        stew(context, "riders_stew", Ingredient.ofItems(Items.MUTTON, Items.COOKED_MUTTON, FoodItemsME.RAW_HORSE,
            FoodItemsME.COOKED_HORSE), Ingredient.ofItem(BarleyItems.BARLEY), Ingredient.ofItem(FarmingItems.ONION));
    }

    private static void stew(Registerable<NamedStew> context, String id, Ingredient... needs) {
        context.register(RegistryKey.of(DishIngredients.NAMED_STEW, MiddleEarth.id(id)),
            new NamedStew("stew." + MiddleEarth.MOD_ID + "." + id, List.of(needs)));
    }
}

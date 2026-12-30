package net.sevenstars.middleearth.features.curing.datagen;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registerable;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;

import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.cooking.CookingItems;
import net.sevenstars.middleearth.features.cooking.berry.BerryItems;
import net.sevenstars.middleearth.features.curing.Cure;
import net.sevenstars.middleearth.features.curing.Curing;
import net.sevenstars.middleearth.features.curing.CuringItems;
import net.sevenstars.middleearth.features.deepcreatures.DeepCreatures;
import net.sevenstars.middleearth.features.dishes.DishIngredients;
import net.sevenstars.middleearth.features.wildlife.EastFish;
import net.sevenstars.middleearth.item.FoodItemsME;
import net.sevenstars.of_beasts_and_wild_things.item.ItemsWT;

import java.util.Optional;

/**
 * Datagen: what each raw meat or fish cures into on a drying rack, by air alone or over smoke where it can be
 * smoked. The look names the rack model it hangs as while it cures.
 */
public final class CuringContent {
    private CuringContent() {
    }

    public static void bootstrap(Registerable<Cure> context) {
        cures(context);
    }

    // Every cure, by the raw item it takes.
    private static void cures(Registerable<Cure> context) {
        airDried(context, Items.BEEF, "meat", DishIngredients.DRIED_MEAT);
        airOrSmoke(context, DeepCreatures.BLIND_CAVE_FISH_ITEM, "cave_fish", DishIngredients.DRIED_BLIND_CAVE_FISH,
            DishIngredients.SMOKED_BLIND_CAVE_FISH);
        airOrSmoke(context, EastFish.CARP, "carp", DishIngredients.DRIED_CARP, DishIngredients.SMOKED_CARP);
        airOrSmoke(context, Items.COD, "cod", DishIngredients.DRIED_COD, DishIngredients.SMOKED_COD);
        airDried(context, Items.MUTTON, "meat", DishIngredients.DRIED_MEAT);
        airOrSmoke(context, EastFish.PERCH, "perch", DishIngredients.DRIED_PERCH, DishIngredients.SMOKED_PERCH);
        airOrSmoke(context, EastFish.PIKE, "pike", DishIngredients.DRIED_PIKE, DishIngredients.SMOKED_PIKE);
        airOrSmoke(context, Items.PORKCHOP, "pork", CuringItems.SALT_PORK, CuringItems.SMOKED_PORK);
        airDried(context, Items.RABBIT, "meat", DishIngredients.DRIED_MEAT);
        airOrSmoke(context, BerryItems.RAW_BACON, "pork", CuringItems.SALT_PORK, CuringItems.SMOKED_PORK);
        airDried(context, CookingItems.RAW_CRAB, "crab_claw", CuringItems.DRIED_CRAB_CLAW, 2);
        airDried(context, CookingItems.RAW_CRAB_CLAW, "crab_claw", CuringItems.DRIED_CRAB_CLAW);
        airDried(context, FoodItemsME.RAW_HORSE, "meat", DishIngredients.DRIED_MEAT);
        airDried(context, CookingItems.RAW_POULTRY_LEG, "poultry_leg", CuringItems.DRIED_POULTRY_LEG);
        airDried(context, CookingItems.RAW_POULTRY_NIBBLES, "nibbles", CuringItems.POULTRY_JERKY);
        airDried(context, ItemsWT.RAW_VENISON, "meat", DishIngredients.DRIED_MEAT);
        airOrSmoke(context, Items.SALMON, "salmon", DishIngredients.DRIED_SALMON, DishIngredients.SMOKED_SALMON);
        airOrSmoke(context, EastFish.STURGEON, "sturgeon", DishIngredients.DRIED_STURGEON,
            DishIngredients.SMOKED_STURGEON);
    }

    private static void airDried(Registerable<Cure> context, Item input, String look, Item air) {
        airDried(context, input, look, air, 1);
    }

    private static void airDried(Registerable<Cure> context, Item input, String look, Item air, int count) {
        register(context, new Cure(input, look, new ItemStack(air, count), Optional.empty()));
    }

    private static void airOrSmoke(Registerable<Cure> context, Item input, String look, Item air, Item smoke) {
        register(context, new Cure(input, look, new ItemStack(air), Optional.of(new ItemStack(smoke))));
    }

    // a cure is keyed by its raw item, under that item's own namespace path
    private static void register(Registerable<Cure> context, Cure cure) {
        String id = Registries.ITEM.getId(cure.input()).getPath();
        context.register(RegistryKey.of(Curing.CURE, MiddleEarth.id(id)), cure);
    }
}

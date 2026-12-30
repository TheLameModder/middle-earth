package net.sevenstars.middleearth.features.cooking.spit.datagen;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registerable;
import net.minecraft.registry.RegistryKey;

import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.cooking.CookingItems;
import net.sevenstars.middleearth.features.cooking.spit.SpitRoast;
import net.sevenstars.middleearth.item.FoodItemsME;
import net.sevenstars.middleearth.registries.DynamicRegistriesME;
import net.sevenstars.of_beasts_and_wild_things.item.ItemsWT;

import java.util.Optional;

/**
 * Datagen: what can turn on a roasting spit. Each roast names the raw item, the portion it carves into and how
 * many, the ticks it takes, the cooked item that shows on the spit and the spit model it uses.
 */
public final class SpitRoastContent {
    private SpitRoastContent() {
    }

    public static void bootstrap(Registerable<SpitRoast> context) {
        roasts(context);
    }

    // Every roast, by its id.
    private static void roasts(Registerable<SpitRoast> context) {
        roast(context, "beef_haunch", CookingItems.BEEF_HAUNCH, Items.COOKED_BEEF, 5, 2000, Items.COOKED_BEEF,
            "beef_haunch");
        roast(context, "chicken", Items.CHICKEN, CookingItems.COOKED_POULTRY_LEG, 3, 1200, Items.COOKED_CHICKEN,
            "chicken");
        roast(context, "duck", ItemsWT.RAW_DUCK, CookingItems.COOKED_POULTRY_LEG, 3, 1200, ItemsWT.COOKED_DUCK,
            "pheasant");
        roast(context, "goose", ItemsWT.RAW_GOOSE, CookingItems.COOKED_POULTRY_LEG, 4, 1400, ItemsWT.COOKED_GOOSE,
            "swan");
        roast(context, "horse_haunch", CookingItems.HORSE_HAUNCH, FoodItemsME.COOKED_HORSE, 5, 2000,
            FoodItemsME.COOKED_HORSE, "horse_haunch");
        roast(context, "mutton_leg", CookingItems.MUTTON_LEG, Items.COOKED_MUTTON, 4, 1600, Items.COOKED_MUTTON,
            "mutton_leg");
        roast(context, "pheasant", ItemsWT.RAW_POULTRY, CookingItems.COOKED_POULTRY_LEG, 3, 1200,
            ItemsWT.COOKED_POULTRY, "pheasant");
        roast(context, "swan", ItemsWT.RAW_SWAN, CookingItems.COOKED_POULTRY_LEG, 5, 1600, ItemsWT.COOKED_SWAN, "swan");
        roast(context, "venison_haunch", CookingItems.VENISON_HAUNCH, ItemsWT.COOKED_VENISON, 5, 2000,
            ItemsWT.COOKED_VENISON, "venison_haunch");
        roast(context, "whole_pig", CookingItems.WHOLE_PIG, Items.COOKED_PORKCHOP, 6, 2400, Items.COOKED_PORKCHOP,
            "pig");
    }

    private static void roast(Registerable<SpitRoast> context, String id, Item input, Item portion, int portions,
                              int ticks, Item roasted, String model) {
        context.register(RegistryKey.of(DynamicRegistriesME.SPIT_ROAST, MiddleEarth.id(id)),
            new SpitRoast(input, new ItemStack(portion), portions, ticks, Optional.of(new ItemStack(roasted)), model));
    }
}

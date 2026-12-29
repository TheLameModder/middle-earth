package net.sevenstars.middleearth.features.meals;

import net.fabricmc.fabric.api.event.registry.DynamicRegistries;
import net.minecraft.component.ComponentType;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.entry.RegistryEntry;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.common.feature.Feature;
import net.sevenstars.middleearth.common.food.HungerDrain;
import net.sevenstars.middleearth.common.food.TableEvents;
import net.sevenstars.middleearth.datageneration.content.TranslationEntries;

import java.util.Map;

/**
 * Meals: named sets of dishes and a drink laid out together on a table, which feed a few people and leave them Well
 * Fed. Meals and drink-and-dish pairings are data ({@code middle-earth/meal}, {@code middle-earth/pairing}).
 */
public final class Meals implements Feature {
    public static final RegistryKey<Registry<Meal>> MEAL = RegistryKey.ofRegistry(MiddleEarth.id("meal"));
    public static final RegistryKey<Registry<Pairing>> PAIRING = RegistryKey.ofRegistry(MiddleEarth.id("pairing"));
    public static final RegistryEntry<StatusEffect> WELL_FED = Registry.registerReference(Registries.STATUS_EFFECT, MiddleEarth.id("well_fed"), new WellFed());
    public static final ComponentType<MealShare> MEAL_SHARE = Registry.register(Registries.DATA_COMPONENT_TYPE, MiddleEarth.id("meal_share"),
        ComponentType.<MealShare>builder().codec(MealShare.CODEC).packetCodec(MealShare.PACKET_CODEC).build());

    private static final String MEAL_KEY = "meal." + MiddleEarth.MOD_ID + ".";
    private static final Map<String, String> NAMES = Map.ofEntries(
        Map.entry("effect." + MiddleEarth.MOD_ID + ".well_fed", "Well Fed"),
        Map.entry(MEAL_KEY + "laid", "The table is laid: %s"),
        Map.entry(MEAL_KEY + "bree_supper", "Bree Supper"),
        Map.entry(MEAL_KEY + "long_expected_party", "The Long-expected Party"),
        Map.entry(MEAL_KEY + "beorns_spread", "Beorn's Spread"),
        Map.entry(MEAL_KEY + "bombadils_table", "Bombadil's Table"),
        Map.entry(MEAL_KEY + "meduseld_feast", "Meduseld Feast"),
        Map.entry(MEAL_KEY + "dwarven_hall_board", "Dwarven Hall Board"),
        Map.entry("rei." + MiddleEarth.MOD_ID + ".meal", "Serves %s; Well Fed for %s min"),
        Map.entry("rei." + MiddleEarth.MOD_ID + ".pairing", "Drink first, then eat within 2 min: Well Fed for %s s"),
        Map.entry("rei." + MiddleEarth.MOD_ID + ".category.meals", "Meals"),
        Map.entry("rei." + MiddleEarth.MOD_ID + ".category.pairings", "Pairings")
    );

    @Override
    public void register() {
        DynamicRegistries.register(MEAL, Meal.CODEC);
        DynamicRegistries.register(PAIRING, Pairing.CODEC);
        HungerDrain.add(WELL_FED, WellFed.KEPT_LEVEL_ONE, WellFed.KEPT_LEVEL_TWO);
        TableEvents.CHANGED.register(MealTables::changed);
        TableEvents.REMOVED.register(MealTables::removed);
        TableEvents.HOLDS.register(MealTables::holds);
        TableEvents.SERVE.register(MealTables::serve);
        TableEvents.DRANK.register(Pairings::drank);
        NAMES.forEach(TranslationEntries.manualEntries::put);
    }
}

package net.sevenstars.middleearth.features.curing;

import net.fabricmc.fabric.api.event.registry.DynamicRegistries;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.common.feature.Feature;
import net.sevenstars.middleearth.datageneration.content.TranslationEntries;
import net.sevenstars.middleearth.features.dishes.DishIngredients;

import java.util.Map;

/**
 * Curing meat and fish: salt raw pieces in the crafting grid ({@link SaltingRecipe}), hang them on the drying rack, and
 * they cure into road food ({@link Cure}, data-driven and synced, since the client draws the hung pieces). The rack
 * refuses unsalted meat and fish; herbs and barley dry as before.
 */
public class Curing implements Feature {
    public static final RegistryKey<Registry<Cure>> CURE = RegistryKey.ofRegistry(MiddleEarth.id("curing"));

    private static final Map<String, String> NAMES = Map.ofEntries(
        Map.entry(Salting.NAME, "Salted %s"),
        Map.entry("item." + MiddleEarth.MOD_ID + ".dried_meat", "Jerky"),
        Map.entry("message." + MiddleEarth.MOD_ID + ".drying_rack.salt_first", "Salt it first"),
        Map.entry("rei." + MiddleEarth.MOD_ID + ".curing", "Salted in the crafting grid, then hung: %s min in open air"),
        Map.entry("rei." + MiddleEarth.MOD_ID + ".curing.smoked", "Salted, then hung over a fire"));

    @Override
    public void register() {
        Feature.load(Salting.class, CuringItems.class);
        TranslationEntries.itemEntries.remove(DishIngredients.DRIED_MEAT);
        NAMES.forEach(TranslationEntries.manualEntries::put);
        DynamicRegistries.registerSynced(CURE, Cure.CODEC);
        Registry.register(Registries.RECIPE_SERIALIZER, MiddleEarth.id("salting"), SaltingRecipe.SERIALIZER);
    }
}

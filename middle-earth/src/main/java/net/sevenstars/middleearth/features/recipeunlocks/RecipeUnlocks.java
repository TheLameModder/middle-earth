package net.sevenstars.middleearth.features.recipeunlocks;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.Recipe;
import net.minecraft.recipe.RecipeEntry;
import net.minecraft.recipe.ServerRecipeManager;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.resource.SynchronousResourceReloader;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.network.ServerRecipeBook;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Recipe unlocks without an advancement per recipe. Each file in data/&lt;namespace&gt;/recipe_unlocks/ maps item ids
 * to the recipes that item unlocks: {"unlocks": {"minecraft:oak_planks": ["middle-earth:oak_bench", ...]}}. When an
 * item enters a player's inventory (vanilla's inventory_changed trigger) the recipes it unlocks that the player
 * doesn't know yet are unlocked, with vanilla's toast. This is what the recipe advancements did, without their
 * progress entries and criterion listeners in every player's tracker. Files are merged, so data packs can add to it.
 * Rebuilt on every data reload; read on the server thread only.
 */
public final class RecipeUnlocks implements ModInitializer {
    static final String FOLDER = "recipe_unlocks";

    private static volatile Map<Item, List<RegistryKey<Recipe<?>>>> unlocks = Map.of();

    @Override
    public void onInitialize() {
        ResourceLoader.get(ResourceType.SERVER_DATA).registerReloader(MiddleEarth.id(FOLDER), (SynchronousResourceReloader) RecipeUnlocks::reload);
    }

    /** Rebuilds the index from the data files; on every data reload. */
    public static void reload(ResourceManager manager) {
        Map<Item, Set<RegistryKey<Recipe<?>>>> loaded = new IdentityHashMap<>();
        for (Map.Entry<Identifier, Resource> file : manager.findResources(FOLDER, id -> id.getPath().endsWith(".json")).entrySet()) {
            try (Reader reader = file.getValue().getReader()) {
                read(JsonParser.parseReader(reader), loaded);
            } catch (IOException | JsonParseException | IllegalStateException exception) {
                MiddleEarth.LOGGER.logWarn("Couldn't read the recipe unlocks in " + file.getKey() + ": " + exception);
            }
        }
        Map<Item, List<RegistryKey<Recipe<?>>>> index = new IdentityHashMap<>();
        loaded.forEach((item, recipes) -> index.put(item, List.copyOf(recipes)));
        unlocks = index;
    }

    private static void read(JsonElement parsed, Map<Item, Set<RegistryKey<Recipe<?>>>> into) {
        JsonObject items = parsed.getAsJsonObject().getAsJsonObject("unlocks");
        for (Map.Entry<String, JsonElement> entry : items.entrySet()) {
            Identifier itemId = Identifier.tryParse(entry.getKey());
            if (itemId == null || !Registries.ITEM.containsId(itemId)) continue;
            Set<RegistryKey<Recipe<?>>> recipes = into.computeIfAbsent(Registries.ITEM.get(itemId), i -> new LinkedHashSet<>());
            JsonArray list = entry.getValue().getAsJsonArray();
            for (JsonElement recipe : list) {
                Identifier recipeId = Identifier.tryParse(recipe.getAsString());
                if (recipeId != null) recipes.add(RegistryKey.of(RegistryKeys.RECIPE, recipeId));
            }
        }
    }

    /**
     * From vanilla's inventory_changed trigger: unlocks the recipes the changed stack's item unlocks that the player
     * doesn't know yet, and returns how many. Known recipes are left out, so they cause no packet and no toast.
     */
    public static int onInventoryChanged(ServerPlayerEntity player, ItemStack stack) {
        if (stack.isEmpty()) return 0;
        List<RegistryKey<Recipe<?>>> recipes = unlocks.get(stack.getItem());
        if (recipes == null) return 0;
        ServerRecipeBook book = player.getRecipeBook();
        ServerRecipeManager manager = player.getEntityWorld().getServer().getRecipeManager();
        List<RecipeEntry<?>> fresh = null;
        for (RegistryKey<Recipe<?>> key : recipes) {
            if (book.isUnlocked(key)) continue;
            RecipeEntry<?> entry = manager.get(key).orElse(null);
            if (entry == null) continue;
            if (fresh == null) fresh = new ArrayList<>(recipes.size());
            fresh.add(entry);
        }
        if (fresh == null) return 0;
        player.unlockRecipes(fresh);
        return fresh.size();
    }

    /** The recipes an item unlocks, for tests. */
    public static List<RegistryKey<Recipe<?>>> unlockedBy(Item item) {
        return unlocks.getOrDefault(item, List.of());
    }
}

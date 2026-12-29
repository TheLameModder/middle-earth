package net.sevenstars.middleearth.datageneration.providers.recipes;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.datagen.v1.FabricDataOutput;
import net.minecraft.advancement.Advancement;
import net.minecraft.advancement.AdvancementCriterion;
import net.minecraft.advancement.AdvancementEntry;
import net.minecraft.advancement.criterion.Criteria;
import net.minecraft.advancement.criterion.InventoryChangedCriterion;
import net.minecraft.data.DataOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.DataWriter;
import net.minecraft.data.recipe.RecipeExporter;
import net.minecraft.item.Item;
import net.minecraft.predicate.NumberRange;
import net.minecraft.predicate.component.ComponentsPredicate;
import net.minecraft.predicate.item.ItemPredicate;
import net.minecraft.recipe.Recipe;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.entry.RegistryEntryList;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Datagen: replaces the per-recipe unlock advancements with the recipe-unlock index (see RecipeUnlocks). A recipe
 * exporter wrapped by {@link #wrap} keeps every recipe but drops each advancement that only unlocks its recipe when
 * one named item enters the inventory, recording item → recipe under the advancement's category instead. Any other
 * advancement (the "impossible" ones the lore pages unlock) is written as before. The provider writes the index once
 * the recipe providers have run, one file per category: data/middle-earth/recipe_unlocks/&lt;category&gt;.json.
 */
public final class RecipeUnlockIndex {
    static final String FOLDER = "recipe_unlocks";
    private static final String RECIPES_PREFIX = "recipes/";

    // category → item id → recipe ids, sorted so the files come out the same on every run
    private final Map<String, Map<String, TreeSet<String>>> unlocks = new TreeMap<>();
    // recipe providers writing through wrap, and how many have finished: the index is refused until all have
    private final AtomicInteger tracked = new AtomicInteger();
    private final AtomicInteger finished = new AtomicInteger();

    /** Called once by each recipe provider that writes through {@link #wrap}. */
    public void track() {
        tracked.incrementAndGet();
    }

    /** A tracked provider's run, counted as finished once it completes. */
    public CompletableFuture<?> finishing(CompletableFuture<?> run) {
        return run.thenRun(finished::incrementAndGet);
    }

    public RecipeExporter wrap(RecipeExporter delegate) {
        return new RecipeExporter() {
            @Override
            public void accept(RegistryKey<Recipe<?>> key, Recipe<?> recipe, @Nullable AdvancementEntry advancement) {
                if (!MiddleEarth.MOD_ID.equals(key.getValue().getNamespace()))
                    throw new IllegalStateException("Recipe " + key.getValue() + " is outside the " + MiddleEarth.MOD_ID + " namespace");
                delegate.accept(key, recipe, record(key, advancement) ? null : advancement);
            }

            // Fabric names a provider's recipes after its mod through this hook; without it they land in minecraft:
            @Override
            public Identifier getRecipeIdentifier(Identifier recipeId) {
                return delegate.getRecipeIdentifier(recipeId);
            }

            @Override
            public Advancement.Builder getAdvancementBuilder() {
                return delegate.getAdvancementBuilder();
            }

            @Override
            public void addRootAdvancement() {
                delegate.addRootAdvancement();
            }
        };
    }

    // true when the advancement is a plain item unlock, now held in the index instead
    private synchronized boolean record(RegistryKey<Recipe<?>> key, @Nullable AdvancementEntry entry) {
        if (entry == null || !entry.id().getPath().startsWith(RECIPES_PREFIX)) return false;
        Advancement advancement = entry.value();
        if (!advancement.rewards().recipes().equals(List.of(key)) || advancement.requirements().requirements().size() != 1) return false;
        List<Item> items = new ArrayList<>();
        for (AdvancementCriterion<?> criterion : advancement.criteria().values()) {
            if (criterion.trigger() == Criteria.RECIPE_UNLOCKED) continue;
            Item item = plainItem(criterion);
            if (item == null) return false;
            items.add(item);
        }
        if (items.isEmpty()) return false;
        String path = entry.id().getPath().substring(RECIPES_PREFIX.length());
        String category = path.contains("/") ? path.substring(0, path.indexOf('/')) : "misc";
        Map<String, TreeSet<String>> byItem = unlocks.computeIfAbsent(category, c -> new TreeMap<>());
        for (Item item : items) byItem.computeIfAbsent(Registries.ITEM.getId(item).toString(), i -> new TreeSet<>()).add(key.getValue().toString());
        return true;
    }

    // the one item an inventory_changed criterion names, when it names exactly one with no other condition
    @Nullable
    private static Item plainItem(AdvancementCriterion<?> criterion) {
        if (criterion.trigger() != Criteria.INVENTORY_CHANGED
                || !(criterion.conditions() instanceof InventoryChangedCriterion.Conditions conditions)) return null;
        if (conditions.player().isPresent() || !conditions.slots().equals(InventoryChangedCriterion.Conditions.Slots.ANY)
                || conditions.items().size() != 1) return null;
        ItemPredicate predicate = conditions.items().getFirst();
        if (!predicate.count().equals(NumberRange.IntRange.ANY) || !predicate.components().equals(ComponentsPredicate.EMPTY)) return null;
        RegistryEntryList<Item> list = predicate.items().orElse(null);
        if (list == null || list.getTagKey().isPresent() || list.size() != 1) return null;
        RegistryEntry<Item> item = list.get(0);
        return item.value();
    }

    /** Writes the index; added to the pack after the recipe providers. */
    public DataProvider provider(FabricDataOutput output) {
        DataOutput.PathResolver files = output.getResolver(DataOutput.OutputType.DATA_PACK, FOLDER);
        return new DataProvider() {
            @Override
            public CompletableFuture<?> run(DataWriter writer) {
                int all = tracked.get(), done = finished.get();
                if (all == 0 || done != all)
                    throw new IllegalStateException("Recipe unlock index reached before its recipe providers finished: " + done + " of " + all);
                List<CompletableFuture<?>> writes = new ArrayList<>();
                synchronized (RecipeUnlockIndex.this) {
                    unlocks.forEach((category, byItem) -> writes.add(DataProvider.writeToPath(writer, json(byItem),
                            files.resolveJson(Identifier.of(MiddleEarth.MOD_ID, category)))));
                }
                return CompletableFuture.allOf(writes.toArray(CompletableFuture[]::new));
            }

            @Override
            public String getName() {
                return "Recipe unlock index";
            }
        };
    }

    private static JsonObject json(Map<String, TreeSet<String>> byItem) {
        JsonObject items = new JsonObject();
        byItem.forEach((item, recipes) -> {
            JsonArray list = new JsonArray();
            recipes.forEach(list::add);
            items.add(item, list);
        });
        JsonObject root = new JsonObject();
        root.add("unlocks", items);
        return root;
    }
}

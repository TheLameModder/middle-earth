package net.sevenstars.middleearth.datageneration.providers.recipes;

import net.fabricmc.fabric.api.recipe.v1.ingredient.DefaultCustomIngredients;
import net.minecraft.advancement.AdvancementCriterion;
import net.minecraft.advancement.AdvancementEntry;
import net.minecraft.advancement.AdvancementRequirements;
import net.minecraft.advancement.AdvancementRewards;
import net.minecraft.advancement.criterion.RecipeUnlockedCriterion;
import net.minecraft.component.ComponentChanges;
import net.minecraft.component.ComponentType;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.data.recipe.CraftingRecipeJsonBuilder;
import net.minecraft.data.recipe.RecipeExporter;
import net.minecraft.data.recipe.RecipeGenerator;
import net.minecraft.item.Item;
import net.minecraft.item.ItemConvertible;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.AbstractCookingRecipe;
import net.minecraft.recipe.CampfireCookingRecipe;
import net.minecraft.recipe.Ingredient;
import net.minecraft.recipe.RawShapedRecipe;
import net.minecraft.recipe.Recipe;
import net.minecraft.recipe.ShapedRecipe;
import net.minecraft.recipe.ShapelessRecipe;
import net.minecraft.recipe.SmeltingRecipe;
import net.minecraft.recipe.SmokingRecipe;
import net.minecraft.recipe.book.CookingRecipeCategory;
import net.minecraft.recipe.book.RecipeCategory;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryEntryLookup;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.registry.tag.TagKey;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.recipe.lapidary.LapidaryRecipeLayouts;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Datagen: what the per-feature recipe content classes build their recipes with. Every recipe is made as its recipe
 * record, so a result may carry components and the category is the one asked for, and is written under an explicit
 * id. A crafting or cooking recipe is unlocked by one item, the first plain item it takes; that plain item unlock goes
 * into the recipe-unlock index rather than an advancement file. A recipe that takes only tags is unlocked by the
 * first tag and keeps its advancement.
 */
public final class RecipeKit {
    // what a cooked food gives in experience, as vanilla's own food recipes do
    private static final float FOOD_XP = 0.35F;

    private final RecipeGenerator generator;
    private final RecipeExporter exporter;
    private final RegistryWrapper.WrapperLookup registries;

    public RecipeKit(RecipeGenerator generator, RecipeExporter exporter, RegistryWrapper.WrapperLookup registries) {
        this.generator = generator;
        this.exporter = exporter;
        this.registries = registries;
    }

    /** A smithing part (rod, ring, scale and so on): the item told apart by the trim of its metal. */
    public Ingredient part(ItemConvertible item, String metal) {
        return with(item, DataComponentTypes.TRIM, LapidaryRecipeLayouts.trim(registries, metal));
    }

    /** That smithing part as a result. */
    public ItemStack partStack(ItemConvertible item, int count, String metal) {
        ItemStack stack = new ItemStack(item, count);
        stack.set(DataComponentTypes.TRIM, LapidaryRecipeLayouts.trim(registries, metal));
        return stack;
    }

    /** The item only when it carries this component value. */
    public <T> Ingredient with(ItemConvertible item, ComponentType<T> type, T value) {
        return DefaultCustomIngredients.components(Ingredient.ofItem(item),
            ComponentChanges.builder().add(type, value).build());
    }

    /** The item only when it lacks this component. */
    public Ingredient without(ItemConvertible item, ComponentType<?> type) {
        return DefaultCustomIngredients.components(Ingredient.ofItem(item),
            ComponentChanges.builder().remove(type).build());
    }

    public Ingredient tag(TagKey<Item> tag) {
        return generator.ingredientFromTag(tag);
    }

    public Shaped shaped(String id, RecipeCategory category, ItemStack result) {
        return new Shaped(id, category, result);
    }

    public Shaped shaped(String id, RecipeCategory category, ItemConvertible result, int count) {
        return new Shaped(id, category, new ItemStack(result, count));
    }

    public Shapeless shapeless(String id, RecipeCategory category, ItemConvertible result, int count) {
        return new Shapeless(id, category, new ItemStack(result, count));
    }

    /** The three cooked-food recipes (furnace, smoker, campfire), with ids "&lt;cooked&gt;_from_&lt;cooker&gt;". */
    public void cookedFood(ItemConvertible raw, ItemConvertible cooked) {
        String path = RecipeGenerator.getItemPath(cooked) + "_from_";
        for (Cooker cooker : Cooker.values()) cook(path + cooker.id, cooker, raw, cooked);
    }

    /** The three cooked-food recipes under "&lt;prefix&gt;_&lt;cooker&gt;" ids. */
    public void cookedFood(String prefix, ItemConvertible raw, ItemConvertible cooked) {
        for (Cooker cooker : Cooker.values()) cook(prefix + "_" + cooker.id, cooker, raw, cooked);
    }

    private void cook(String id, Cooker cooker, ItemConvertible raw, ItemConvertible cooked) {
        cooking(id, cooker, CookingRecipeCategory.FOOD, RecipeCategory.FOOD, raw, cooked, FOOD_XP, cooker.foodTime);
    }

    /** One cooking recipe with its own category, experience and time. */
    public void cooking(String id, Cooker cooker, CookingRecipeCategory category, RecipeCategory bookCategory,
                        ItemConvertible input, ItemConvertible output, float experience, int time) {
        cooking(id, cooker, category, bookCategory, Ingredient.ofItem(input), unlock(input), output, experience, time);
    }

    /** One cooking recipe taking anything in a tag. */
    public void cooking(String id, Cooker cooker, CookingRecipeCategory category, RecipeCategory bookCategory,
                        TagKey<Item> input, ItemConvertible output, float experience, int time) {
        cooking(id, cooker, category, bookCategory, tag(input), unlock(input), output, experience, time);
    }

    private void cooking(String id, Cooker cooker, CookingRecipeCategory category, RecipeCategory bookCategory,
                         Ingredient input, Unlock unlock, ItemConvertible output, float experience, int time) {
        AbstractCookingRecipe recipe = cooker.factory.create("", category, input, new ItemStack(output), experience,
            time);
        export(id, bookCategory, recipe, unlock);
    }

    /** A recipe record built elsewhere, unlocked by holding one item. */
    public void unlockedBy(String id, RecipeCategory category, Recipe<?> recipe, ItemConvertible item) {
        export(id, category, recipe, unlock(item));
    }

    /** A recipe from one of the mod's own builders, such as the artisan table's, unlocked by holding one item. */
    public void offer(String id, CraftingRecipeJsonBuilder builder, ItemConvertible unlock) {
        builder.criterion(RecipeGenerator.hasItem(unlock), generator.conditionsFromItem(unlock)).offerTo(exporter, id);
    }

    /** The item registry, for builders that look up item tags themselves. */
    public RegistryEntryLookup<Item> items() {
        return registries.getOrThrow(RegistryKeys.ITEM);
    }

    /** A recipe with its own serializer and no unlock, such as the special crafting recipes. */
    public void special(String id, Recipe<?> recipe) {
        exporter.accept(key(id), recipe, null);
    }

    // what unlocks a recipe: holding one item, or holding anything in one tag
    private record Unlock(String name, AdvancementCriterion<?> criterion, boolean plainItem) {
    }

    private Unlock unlock(ItemConvertible item) {
        return new Unlock(RecipeGenerator.hasItem(item), generator.conditionsFromItem(item), true);
    }

    private Unlock unlock(TagKey<Item> tag) {
        return new Unlock("has_" + tag.id().getPath().replace('/', '_'), generator.conditionsFromTag(tag), false);
    }

    private void export(String id, RecipeCategory category, Recipe<?> recipe, Unlock unlock) {
        RegistryKey<Recipe<?>> key = key(id);
        AdvancementEntry advancement = exporter.getAdvancementBuilder()
            .criterion("has_the_recipe", RecipeUnlockedCriterion.create(key))
            .criterion(unlock.name(), unlock.criterion())
            .rewards(AdvancementRewards.Builder.recipe(key))
            .criteriaMerger(AdvancementRequirements.CriterionMerger.OR)
            .build(key.getValue().withPrefixedPath("recipes/" + category.getName() + "/"));
        exporter.accept(key, recipe, advancement);
    }

    private static RegistryKey<Recipe<?>> key(String id) {
        return RegistryKey.of(RegistryKeys.RECIPE, MiddleEarth.id(id));
    }

    /** The three cookers, with their recipe ids and cooked-food times in ticks. */
    public enum Cooker {
        SMELTING("smelting", 200, SmeltingRecipe::new),
        SMOKING("smoking", 100, SmokingRecipe::new),
        CAMPFIRE("campfire_cooking", 600, CampfireCookingRecipe::new);

        final String id;
        final int foodTime;
        final AbstractCookingRecipe.RecipeFactory<?> factory;

        Cooker(String id, int foodTime, AbstractCookingRecipe.RecipeFactory<?> factory) {
            this.id = id;
            this.foodTime = foodTime;
            this.factory = factory;
        }
    }

    /** A shaped crafting recipe; its unlock is the first plain item in the pattern, read row by row. */
    public final class Shaped {
        private final String id;
        private final RecipeCategory category;
        private final ItemStack result;
        private final List<String> pattern = new ArrayList<>();
        private final Map<Character, Ingredient> keys = new LinkedHashMap<>();
        private final Map<Character, Unlock> unlocks = new LinkedHashMap<>();

        private Shaped(String id, RecipeCategory category, ItemStack result) {
            this.id = id;
            this.category = category;
            this.result = result;
        }

        public Shaped pattern(String... rows) {
            pattern.addAll(List.of(rows));
            return this;
        }

        public Shaped key(char symbol, ItemConvertible item) {
            return put(symbol, Ingredient.ofItem(item), unlock(item));
        }

        public Shaped key(char symbol, TagKey<Item> tag) {
            return put(symbol, tag(tag), unlock(tag));
        }

        /** A component-matched ingredient, unlocked by its base item. */
        public Shaped key(char symbol, Ingredient ingredient, ItemConvertible base) {
            return put(symbol, ingredient, unlock(base));
        }

        private Shaped put(char symbol, Ingredient ingredient, Unlock unlock) {
            keys.put(symbol, ingredient);
            unlocks.put(symbol, unlock);
            return this;
        }

        public void offer() {
            ShapedRecipe recipe = new ShapedRecipe("", CraftingRecipeJsonBuilder.toCraftingCategory(category),
                RawShapedRecipe.create(keys, pattern), result);
            export(id, category, recipe, firstUnlock());
        }

        private Unlock firstUnlock() {
            Unlock tag = null;
            for (String row : pattern) {
                for (char symbol : row.toCharArray()) {
                    Unlock unlock = unlocks.get(symbol);
                    if (unlock == null) continue;
                    if (unlock.plainItem()) return unlock;
                    if (tag == null) tag = unlock;
                }
            }
            return tag;
        }
    }

    /** A shapeless crafting recipe; its unlock is the first plain item it takes. */
    public final class Shapeless {
        private final String id;
        private final RecipeCategory category;
        private final ItemStack result;
        private final List<Ingredient> inputs = new ArrayList<>();
        private Unlock itemUnlock;
        private Unlock tagUnlock;

        private Shapeless(String id, RecipeCategory category, ItemStack result) {
            this.id = id;
            this.category = category;
            this.result = result;
        }

        public Shapeless input(ItemConvertible... items) {
            for (ItemConvertible item : items) {
                inputs.add(Ingredient.ofItem(item));
                if (itemUnlock == null) itemUnlock = unlock(item);
            }
            return this;
        }

        public Shapeless input(TagKey<Item> tag) {
            inputs.add(tag(tag));
            if (tagUnlock == null) tagUnlock = unlock(tag);
            return this;
        }

        public void offer() {
            ShapelessRecipe recipe = new ShapelessRecipe("", CraftingRecipeJsonBuilder.toCraftingCategory(category),
                result, List.copyOf(inputs));
            export(id, category, recipe, itemUnlock != null ? itemUnlock : tagUnlock);
        }
    }
}

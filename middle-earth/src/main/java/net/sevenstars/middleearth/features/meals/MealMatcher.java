package net.sevenstars.middleearth.features.meals;

import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.StreamSupport;

/**
 * Finds the meal a table holds. Each of a meal's parts needs a dish of its own (two roasts need two plates), and one
 * of its drinks must stand nearby. Meals with more parts are tried first, so a larger meal wins over one it contains.
 */
public final class MealMatcher {
    private MealMatcher() {
    }

    /** Which dish each part of the meal took, by index into the dishes list. */
    public record Match<K>(K meal, int[] dishIndex) {
    }

    public static <K> Optional<Match<K>> find(Iterable<K> meals, Function<K, Meal> meal, List<ItemStack> dishes, List<Identifier> drinks) {
        return StreamSupport.stream(meals.spliterator(), false)
            .sorted(Comparator.comparingInt((K key) -> meal.apply(key).dishes().size()).reversed())
            .filter(key -> drinks.stream().anyMatch(meal.apply(key)::takes))
            .map(key -> assign(meal.apply(key).dishes(), dishes).map(used -> new Match<>(key, used)))
            .flatMap(Optional::stream)
            .findFirst();
    }

    /** Gives each part a distinct dish, backtracking when an earlier part took the only dish a later part fits. */
    static Optional<int[]> assign(List<MealPart> parts, List<ItemStack> dishes) {
        int[] used = new int[parts.size()];
        boolean[] taken = new boolean[dishes.size()];
        return place(parts, dishes, 0, used, taken) ? Optional.of(used) : Optional.empty();
    }

    private static boolean place(List<MealPart> parts, List<ItemStack> dishes, int part, int[] used, boolean[] taken) {
        if (part == parts.size()) return true;
        for (int i = 0; i < dishes.size(); i++) {
            if (taken[i] || !parts.get(part).test(dishes.get(i))) continue;
            taken[i] = true;
            used[part] = i;
            if (place(parts, dishes, part + 1, used, taken)) return true;
            taken[i] = false;
        }
        return false;
    }
}

package net.sevenstars.middleearth.features.meals.compat;

import me.shedaniel.rei.api.common.category.CategoryIdentifier;
import me.shedaniel.rei.api.common.entry.EntryIngredient;
import me.shedaniel.rei.api.common.registry.display.ServerDisplayRegistry;
import me.shedaniel.rei.api.common.util.EntryIngredients;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.cooking.CookingBlocks;
import net.sevenstars.middleearth.features.cooking.brew.BrewContents;
import net.sevenstars.middleearth.features.cooking.brew.BrewItems;
import net.sevenstars.middleearth.features.cooking.brew.DrinkVesselItem;
import net.sevenstars.middleearth.features.cooking.compat.CookingDisplay;
import net.sevenstars.middleearth.features.meals.Meal;
import net.sevenstars.middleearth.features.meals.MealPart;
import net.sevenstars.middleearth.features.meals.Meals;
import net.sevenstars.middleearth.features.meals.Pairing;

import java.util.ArrayList;
import java.util.List;

/** REI pages for meals (the dishes and drink to lay, and a plate under the meal's name) and for drink-and-dish pairings. */
public final class MealDisplays {
    public static final CategoryIdentifier<CookingDisplay> MEALS = CategoryIdentifier.of(MiddleEarth.MOD_ID, "meals");
    public static final CategoryIdentifier<CookingDisplay> PAIRINGS = CategoryIdentifier.of(MiddleEarth.MOD_ID, "pairings");
    private static final String MEAL_NOTE = "rei." + MiddleEarth.MOD_ID + ".meal";
    private static final String PAIRING_NOTE = "rei." + MiddleEarth.MOD_ID + ".pairing";
    private static final int SECONDS_PER_MINUTE = 60;

    private MealDisplays() {
    }

    public static void register(ServerDisplayRegistry registry, MinecraftServer server) {
        ServerWorld world = server.getOverworld();
        server.getRegistryManager().getOptional(Meals.MEAL).ifPresent(meals -> meals.forEach(meal -> registry.add(meal(world, meal))));
        server.getRegistryManager().getOptional(Meals.PAIRING).ifPresent(pairings -> pairings.forEach(pairing -> registry.add(pairing(world, pairing))));
    }

    private static CookingDisplay meal(ServerWorld world, Meal meal) {
        List<EntryIngredient> inputs = new ArrayList<>();
        for (MealPart part : meal.dishes()) inputs.add(EntryIngredients.ofIngredient(part.item()));
        inputs.add(drinks(world, meal.drinks()));
        ItemStack laid = new ItemStack(CookingBlocks.CERAMIC_PLATE);
        laid.set(DataComponentTypes.ITEM_NAME, Text.translatable(meal.name()));
        return new CookingDisplay(MEALS.getIdentifier(), inputs, List.of(EntryIngredients.of(laid)), MEAL_NOTE,
            List.of(String.valueOf(meal.servings()), String.valueOf(meal.wellFedSeconds() / SECONDS_PER_MINUTE)));
    }

    private static CookingDisplay pairing(ServerWorld world, Pairing pairing) {
        return new CookingDisplay(PAIRINGS.getIdentifier(), List.of(drinks(world, pairing.drinks()), EntryIngredients.ofIngredient(pairing.dish())),
            List.of(), PAIRING_NOTE, List.of(String.valueOf(pairing.seconds())));
    }

    private static EntryIngredient drinks(ServerWorld world, List<Identifier> brews) {
        return EntryIngredients.ofItemStacks(brews.stream()
            .map(brew -> DrinkVesselItem.fill(new ItemStack(BrewItems.WOODEN_TANKARD), world, BrewContents.base(brew))).toList());
    }
}

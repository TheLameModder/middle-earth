package net.sevenstars.middleearth.features.meals.datagen;

import net.minecraft.item.ItemConvertible;
import net.minecraft.item.Items;
import net.minecraft.recipe.Ingredient;
import net.minecraft.registry.Registerable;
import net.minecraft.registry.RegistryKey;
import net.minecraft.util.Identifier;

import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.datageneration.providers.dynamic.BootstrapItems;
import net.sevenstars.middleearth.features.cooking.CookingItems;
import net.sevenstars.middleearth.features.cooking.barley.BarleyItems;
import net.sevenstars.middleearth.features.cooking.caraway.CarawayItems;
import net.sevenstars.middleearth.features.cooking.cheese.Cheese;
import net.sevenstars.middleearth.features.cooking.datagen.CookingTagContent;
import net.sevenstars.middleearth.features.dishes.DishIngredients;
import net.sevenstars.middleearth.features.dishes.Dishes;
import net.sevenstars.middleearth.features.drinks.DrinkIngredients;
import net.sevenstars.middleearth.features.meals.Meal;
import net.sevenstars.middleearth.features.meals.MealPart;
import net.sevenstars.middleearth.features.meals.Meals;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Datagen: the laid meals. Each lists the dishes that must be set out together and the brews that go with them;
 * a feast serves more and keeps its guests well fed for longer than an everyday meal.
 */
public final class MealContent {
    // an everyday meal, as the meal file reads one with these left out
    private static final int MEAL_SERVINGS = 4;
    private static final int MEAL_WELL_FED_SECONDS = 600;
    private static final int FEAST_SERVINGS = 8;
    private static final int FEAST_WELL_FED_SECONDS = 900;

    private MealContent() {
    }

    public static void bootstrap(Registerable<Meal> context) {
        meals(context);
    }

    // Every meal, by its id.
    private static void meals(Registerable<Meal> context) {
        meal(context, "beorns_spread", List.of(dish(Items.BREAD), dish(DrinkIngredients.BUTTER),
            dish(Items.HONEY_BOTTLE), dish(DishIngredients.CLOTTED_CREAM)), "mead", "spiced_mead", "juniper_mead",
            "beorns_mead");
        meal(context, "bombadils_table", List.of(dish(Items.BREAD), dish(Items.HONEY_BOTTLE),
            dish(DishIngredients.CLOTTED_CREAM), dish(Items.HONEYCOMB)), "milk");
        meal(context, "bree_supper", List.of(dish(Dishes.PORK_PIE), dish(DishIngredients.PICKLES), dish(Items.BREAD)),
            "bree_beer");
        meal(context, "dwarven_hall_board", List.of(dish(Dishes.OATCAKES), namedStew(CookingItems.STEW,
            "cave_fish_and_mushroom_stew"), dish(Cheese.WEDGE)), "stout");
        feast(context, "long_expected_party", List.of(dish(Dishes.COLD_CHICKEN_AND_PICKLES), dish(Dishes.MINCE_PIE),
            dish(Dishes.BUTTERED_SCONES), dish(CarawayItems.SEED_CAKE)), "red_wine");
        feast(context, "meduseld_feast", List.of(dish(BootstrapItems.tag(context, CookingTagContent.ROASTS)),
            dish(BootstrapItems.tag(context, CookingTagContent.ROASTS)), dish(BarleyItems.BARLEY_BREAD),
            dish(Cheese.WEDGE)), "mead", "spiced_mead", "juniper_mead", "beorns_mead");
    }

    private static void meal(Registerable<Meal> context, String id, List<MealPart> dishes, String... drinks) {
        register(context, id, new Meal(name(id), dishes, brews(drinks), MEAL_SERVINGS, false, MEAL_WELL_FED_SECONDS));
    }

    private static void feast(Registerable<Meal> context, String id, List<MealPart> dishes, String... drinks) {
        register(context, id, new Meal(name(id), dishes, brews(drinks), FEAST_SERVINGS, true, FEAST_WELL_FED_SECONDS));
    }

    private static void register(Registerable<Meal> context, String id, Meal meal) {
        context.register(RegistryKey.of(Meals.MEAL, MiddleEarth.id(id)), meal);
    }

    private static MealPart dish(ItemConvertible item) {
        return dish(Ingredient.ofItem(item));
    }

    private static MealPart dish(Ingredient ingredient) {
        return new MealPart(ingredient, Optional.empty());
    }

    // a dish that must carry this named stew's name, not just be the item
    private static MealPart namedStew(ItemConvertible item, String stew) {
        return new MealPart(Ingredient.ofItem(item), Optional.of("stew." + MiddleEarth.MOD_ID + "." + stew));
    }

    private static String name(String id) {
        return "meal." + MiddleEarth.MOD_ID + "." + id;
    }

    private static List<Identifier> brews(String... names) {
        return Arrays.stream(names).map(MiddleEarth::id).toList();
    }
}

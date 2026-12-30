package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.FoodComponent;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.recipe.Ingredient;
import net.minecraft.registry.Registries;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableTextContent;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.cooking.CookingItems;
import net.sevenstars.middleearth.features.cooking.CookingRecipes;
import net.sevenstars.middleearth.features.cooking.recipe.CrockpotRecipe;
import net.sevenstars.middleearth.features.curing.Cure;
import net.sevenstars.middleearth.features.deepcreatures.DeepCreatures;
import net.sevenstars.middleearth.features.dishes.DishIngredients;
import net.sevenstars.middleearth.features.dishes.Dishes;
import net.sevenstars.middleearth.features.dishes.NamedStew;
import net.sevenstars.middleearth.features.wildlife.EastFish;
import net.sevenstars.middleearth.item.DataComponentTypesME;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The dishes: named crockpot stews, the fish and meat on the drying rack, and the dishes' food and bowls. */
public class DishTests {
    private static Item me(String path) {
        return Registries.ITEM.get(MiddleEarth.id(path));
    }

    @GameTest
    public void namedStewNeedsEveryIngredientGroup(TestContext context) {
        NamedStew riders = new NamedStew("stew.test", List.of(Ingredient.ofItems(Items.MUTTON, Items.COOKED_MUTTON), Ingredient.ofItems(Items.CARROT)));
        context.assertTrue(riders.matches(List.of(Items.COOKED_MUTTON, Items.CARROT)), "every group covered");
        context.assertTrue(riders.matches(List.of(Items.CARROT, Items.POTATO, Items.MUTTON)), "extra ingredients are allowed");
        context.assertFalse(riders.matches(List.of(Items.MUTTON, Items.POTATO)), "a missing group fails");
        context.assertFalse(riders.matches(List.of()), "an empty pot fails");
        context.complete();
    }

    // the pot makes one serving per serving of liquid, so a set count above one would never apply
    @GameTest
    public void everyCrockpotRecipeMakesOneItemPerServing(TestContext context) {
        var recipes = context.getWorld().getRecipeManager().values().stream()
            .filter(entry -> entry.value().getType() == CookingRecipes.CROCKPOT).toList();
        context.assertFalse(recipes.isEmpty(), "crockpot recipes load");
        recipes.forEach(entry -> context.assertTrue(((CrockpotRecipe) entry.value()).output.getCount() == 1,
            entry.id().getValue() + " makes one item per serving"));
        context.complete();
    }

    @GameTest
    public void crockpotStewTakesItsNameFromData(TestContext context) {
        ItemStack stew = new ItemStack(CookingItems.STEW);
        stew.set(DataComponentTypesME.STEW_INGREDIENTS, List.of(Items.MUTTON, me("barley"), me("onion")));
        NamedStew.stamp(context.getWorld(), stew);
        Text name = stew.get(DataComponentTypes.ITEM_NAME);
        context.assertTrue(name != null && name.getContent() instanceof TranslatableTextContent t
            && t.getKey().equals("stew.middle-earth.riders_stew"), "mutton, barley and onion make Riders' Stew");

        ItemStack plain = new ItemStack(CookingItems.STEW);
        plain.set(DataComponentTypesME.STEW_INGREDIENTS, List.of(Items.CARROT, Items.POTATO));
        NamedStew.stamp(context.getWorld(), plain);
        context.assertTrue(plain.get(DataComponentTypes.ITEM_NAME) == null || !(plain.get(DataComponentTypes.ITEM_NAME).getContent()
            instanceof TranslatableTextContent t2 && t2.getKey().startsWith("stew.")), "a plain stew keeps its name");
        context.complete();
    }

    @GameTest
    public void eachFishDriesAndSmokesIntoItsOwnItems(TestContext context) {
        Map<Item, Item[]> fish = Map.of(
            Items.COD, new Item[]{DishIngredients.DRIED_COD, DishIngredients.SMOKED_COD},
            Items.SALMON, new Item[]{DishIngredients.DRIED_SALMON, DishIngredients.SMOKED_SALMON},
            DeepCreatures.BLIND_CAVE_FISH_ITEM, new Item[]{DishIngredients.DRIED_BLIND_CAVE_FISH, DishIngredients.SMOKED_BLIND_CAVE_FISH},
            EastFish.PIKE, new Item[]{DishIngredients.DRIED_PIKE, DishIngredients.SMOKED_PIKE},
            EastFish.PERCH, new Item[]{DishIngredients.DRIED_PERCH, DishIngredients.SMOKED_PERCH},
            EastFish.CARP, new Item[]{DishIngredients.DRIED_CARP, DishIngredients.SMOKED_CARP},
            EastFish.STURGEON, new Item[]{DishIngredients.DRIED_STURGEON, DishIngredients.SMOKED_STURGEON});
        Set<String> looks = new HashSet<>();
        var world = context.getWorld();
        fish.forEach((raw, out) -> {
            Cure cure = Cure.of(world, raw);
            String id = Registries.ITEM.getId(raw).toString();
            context.assertTrue(cure != null, id + " cures on the rack");
            context.assertTrue(cure.air().isOf(out[0]) && cure.smoked().isOf(out[1]), id + " dries and smokes into its own items");
            String[] dried = Cure.look(world, out[0]), smoked = Cure.look(world, out[1]);
            context.assertTrue(dried != null && smoked != null && cure.look().equals(dried[0]) && cure.look().equals(smoked[0]),
                id + " keeps its look once dried or smoked");
            context.assertEquals(Cure.SMOKED_STAGE, smoked[1], id + " smoked shows stage 4");
            looks.add(cure.look());
        });
        context.assertEquals(fish.size(), looks.size(), "every fish has its own look");
        for (Item meat : new Item[]{Items.BEEF, Items.MUTTON}) {
            Cure cure = Cure.of(world, meat);
            context.assertTrue(cure != null && cure.air().isOf(DishIngredients.DRIED_MEAT), "red meat cures into Jerky");
        }
        context.complete();
    }

    @GameTest
    public void dishesFeedAsPlannedAndBowlsComeBack(TestContext context) {
        FoodComponent breakfast = Dishes.SECOND_BREAKFAST.getComponents().get(DataComponentTypes.FOOD);
        context.assertTrue(breakfast != null && breakfast.nutrition() == 12 && Math.abs(breakfast.saturation() - 24.0F) < 1.0E-4F,
            "Second Breakfast is 12 at modifier 1.0");
        for (Item bowl : new Item[]{Dishes.BOILED_TATERS, Dishes.MASHED_TATERS, Dishes.FISH_AND_CHIPS, Dishes.SPICED_LAMB, Dishes.MILLET_PORRIDGE}) {
            String id = Registries.ITEM.getId(bowl).toString();
            context.assertEquals(1, bowl.getMaxCount(), id + " stacks to 1");
            var remainder = bowl.getComponents().get(DataComponentTypes.USE_REMAINDER);
            context.assertTrue(remainder != null && remainder.convertInto().isOf(Items.BOWL), id + " gives its bowl back");
        }
        context.assertEquals(64, Dishes.OATCAKES.getMaxCount(), "oatcakes stack full");
        context.complete();
    }
}

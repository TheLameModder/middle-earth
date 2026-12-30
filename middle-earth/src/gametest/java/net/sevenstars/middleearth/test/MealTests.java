package net.sevenstars.middleearth.test;

import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.FoodComponent;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.recipe.Ingredient;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.GameMode;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.common.food.HungerDrain;
import net.sevenstars.middleearth.common.food.TableEvents;
import net.sevenstars.middleearth.features.cooking.CookingBlocks;
import net.sevenstars.middleearth.features.cooking.CookingItems;
import net.sevenstars.middleearth.features.cooking.block.plate.PlateBlockEntity;
import net.sevenstars.middleearth.features.cooking.brew.BrewBlocks;
import net.sevenstars.middleearth.features.cooking.brew.BrewContents;
import net.sevenstars.middleearth.features.cooking.brew.BrewItems;
import net.sevenstars.middleearth.features.cooking.brew.DrinkVesselItem;
import net.sevenstars.middleearth.features.cooking.brew.SetDrinksBlockEntity;
import net.sevenstars.middleearth.features.cooking.pot.CookPot;
import net.sevenstars.middleearth.features.meals.LaidMeals;
import net.sevenstars.middleearth.features.meals.LaidMeals.Eater;
import net.sevenstars.middleearth.features.meals.LaidMeals.LaidMeal;
import net.sevenstars.middleearth.features.meals.Meal;
import net.sevenstars.middleearth.features.meals.MealMatcher;
import net.sevenstars.middleearth.features.meals.MealPart;
import net.sevenstars.middleearth.features.meals.MealShare;
import net.sevenstars.middleearth.features.meals.MealTables;
import net.sevenstars.middleearth.features.meals.Meals;
import net.sevenstars.middleearth.features.meals.Pairings;
import net.sevenstars.middleearth.features.meals.WellFed;
import net.sevenstars.middleearth.features.world.fellowship.FellowshipBook;
import net.sevenstars.middleearth.features.world.fellowship.Fellowships;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/** Meals: matching a table to meal data, laying and serving meals on real plates, the saved state, Well Fed and pairings. */
public class MealTests {
    private static final Identifier ALE = MiddleEarth.id("ale");
    private static final Identifier MEAD = MiddleEarth.id("mead");
    private static final float EPSILON = 1.0E-4F;

    private static MealPart part(ItemStack stack) {
        return new MealPart(Ingredient.ofItems(stack.getItem()), Optional.empty());
    }

    private static Meal meal(String name, List<MealPart> parts, Identifier drink) {
        return new Meal(name, parts, List.of(drink), 4, false, 600);
    }

    @GameTest
    public void aMealNeedsEveryDishAndItsDrink(TestContext context) {
        ItemStack bread = new ItemStack(Items.BREAD);
        ItemStack apple = new ItemStack(Items.APPLE);
        ItemStack beef = new ItemStack(Items.COOKED_BEEF);
        Meal supper = meal("supper", List.of(part(bread), part(apple), part(beef)), ALE);
        List<Meal> meals = List.of(supper);

        context.assertTrue(MealMatcher.find(meals, Function.identity(), List.of(beef, bread, apple), List.of(ALE)).isPresent(), "every dish and the drink lay it");
        context.assertFalse(MealMatcher.find(meals, Function.identity(), List.of(beef, bread, apple), List.of(MEAD)).isPresent(), "the wrong drink does not");
        context.assertFalse(MealMatcher.find(meals, Function.identity(), List.of(beef, bread, apple), List.of()).isPresent(), "no drink does not");
        context.assertFalse(MealMatcher.find(meals, Function.identity(), List.of(beef, bread), List.of(ALE)).isPresent(), "a missing dish does not");
        context.complete();
    }

    @GameTest
    public void eachPartTakesItsOwnDishAndTheLargerMealWins(TestContext context) {
        ItemStack bread = new ItemStack(Items.BREAD);
        ItemStack beef = new ItemStack(Items.COOKED_BEEF);
        ItemStack apple = new ItemStack(Items.APPLE);
        Meal twoRoasts = meal("two_roasts", List.of(part(beef), part(beef), part(bread)), MEAD);
        context.assertFalse(MealMatcher.find(List.of(twoRoasts), Function.identity(), List.of(beef, bread, apple), List.of(MEAD)).isPresent(),
            "one roast can't fill two roast places");
        context.assertTrue(MealMatcher.find(List.of(twoRoasts), Function.identity(), List.of(beef, bread, beef.copy()), List.of(MEAD)).isPresent(),
            "two roasts fill them");

        Meal small = meal("small", List.of(part(bread), part(beef), part(apple)), MEAD);
        Meal large = meal("large", List.of(part(bread), part(beef), part(apple), part(beef)), MEAD);
        Optional<MealMatcher.Match<Meal>> match = MealMatcher.find(List.of(small, large), Function.identity(),
            List.of(bread, beef, apple, beef.copy()), List.of(MEAD));
        context.assertTrue(match.isPresent() && match.get().meal() == large, "the larger meal it contains wins");
        context.complete();
    }

    @GameTest
    public void aNamedPartNeedsTheNamedStew(TestContext context) {
        MealPart caveStew = new MealPart(Ingredient.ofItems(CookingItems.STEW), Optional.of("stew.middle-earth.cave_fish_and_mushroom_stew"));
        ItemStack named = new ItemStack(CookingItems.STEW);
        named.set(DataComponentTypes.ITEM_NAME, Text.translatable("stew.middle-earth.cave_fish_and_mushroom_stew"));
        context.assertTrue(caveStew.test(named), "the named stew fits");
        context.assertFalse(caveStew.test(new ItemStack(CookingItems.STEW)), "a plain stew does not");
        context.complete();
    }

    @GameTest
    public void theMealDataLoads(TestContext context) {
        var meals = context.getWorld().getRegistryManager().getOrThrow(Meals.MEAL);
        for (String id : List.of("bree_supper", "long_expected_party", "beorns_spread", "bombadils_table", "meduseld_feast", "dwarven_hall_board")) {
            context.assertTrue(meals.containsId(MiddleEarth.id(id)), id + " is loaded");
        }
        context.assertTrue(meals.get(MiddleEarth.id("meduseld_feast")).feast(), "the Meduseld Feast is a feast");
        context.assertTrue(context.getWorld().getRegistryManager().getOrThrow(Meals.PAIRING).size() > 0, "pairings are loaded");
        context.complete();
    }

    @GameTest
    public void aLaidMealSurvivesSaving(TestContext context) {
        UUID eater = UUID.randomUUID();
        LaidMeal laid = new LaidMeal(MiddleEarth.id("bree_supper"), List.of(new BlockPos(1, 2, 3), new BlockPos(2, 2, 3)), 3,
            List.of(new Eater(eater, 1234L)), true);
        LaidMeal back = LaidMeal.CODEC.parse(JsonOps.INSTANCE, LaidMeal.CODEC.encodeStart(JsonOps.INSTANCE, laid).getOrThrow()).getOrThrow();
        context.assertEquals(laid, back, "a laid meal reads back as written");
        context.complete();
    }

    @GameTest
    public void laidMealsAreCappedOldestFirst(TestContext context) {
        LaidMeals laid = new LaidMeals();
        for (int i = 0; i <= LaidMeals.MAX_LAID; i++) {
            laid.lay(new LaidMeal(MiddleEarth.id("bree_supper"), List.of(new BlockPos(i * 8, 0, 0)), 4, List.of(), false), lead -> false);
        }
        context.assertEquals(LaidMeals.MAX_LAID, laid.size(), "the count stays at the cap");
        context.assertFalse(laid.isLaid(BlockPos.ORIGIN), "the oldest meal was dropped");
        context.assertTrue(laid.isLaid(new BlockPos(LaidMeals.MAX_LAID * 8, 0, 0)), "the newest meal is kept");
        context.complete();
    }

    @GameTest
    public void wellFedSlowsHungerAndCannotBeAddedTwice(TestContext context) {
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        context.assertTrue(Math.abs(HungerDrain.scale(player, 1F) - 1F) < EPSILON, "no effect, no change");
        player.addStatusEffect(new StatusEffectInstance(Meals.WELL_FED, 200, 0));
        context.assertTrue(Math.abs(HungerDrain.scale(player, 1F) - WellFed.KEPT_LEVEL_ONE) < EPSILON, "Well Fed I keeps its share");
        player.addStatusEffect(new StatusEffectInstance(Meals.WELL_FED, 200, 1));
        context.assertTrue(Math.abs(HungerDrain.scale(player, 1F) - WellFed.KEPT_LEVEL_TWO) < EPSILON, "Well Fed II keeps less");
        boolean threw = false;
        try {
            HungerDrain.add(Meals.WELL_FED, 1F);
        } catch (IllegalStateException expected) {
            threw = true;
        }
        context.assertTrue(threw, "a second drain for the same effect is refused");
        context.complete();
    }

    private static Item me(String path) {
        return Registries.ITEM.get(MiddleEarth.id(path));
    }

    /** Sets plates in a row at y 1 on a stone floor, one dish each, and returns their absolute positions. */
    private static List<BlockPos> plates(TestContext context, int z, Item... dishes) {
        List<BlockPos> placed = new ArrayList<>();
        for (int i = 0; i < dishes.length; i++) {
            BlockPos rel = new BlockPos(1 + i, 1, z);
            context.setBlockState(rel.down(), Blocks.STONE);
            context.setBlockState(rel, CookingBlocks.CERAMIC_PLATE);
            BlockPos abs = context.getAbsolutePos(rel);
            if (context.getWorld().getBlockEntity(abs) instanceof PlateBlockEntity plate) plate.setStack(new ItemStack(dishes[i]));
            placed.add(abs);
        }
        return placed;
    }

    /** Sets a full vessel of {@code brew} down beside the row of plates. */
    private static void drink(TestContext context, int z, String brew) {
        // beside the middle of the row, so a row of up to five plates is within reach
        BlockPos rel = new BlockPos(3, 1, z + 1);
        context.setBlockState(rel.down(), Blocks.STONE);
        context.setBlockState(rel, BrewBlocks.SET_DRINKS);
        ServerWorld world = context.getWorld();
        if (world.getBlockEntity(context.getAbsolutePos(rel)) instanceof SetDrinksBlockEntity drinks) {
            drinks.put(0, DrinkVesselItem.fill(new ItemStack(BrewItems.WOODEN_TANKARD), world, BrewContents.base(MiddleEarth.id(brew))));
        }
    }

    private static boolean emptyPlate(ServerWorld world, BlockPos pos) {
        return world.getBlockEntity(pos) instanceof PlateBlockEntity plate && (plate.getStack() == null || plate.getStack().isEmpty());
    }

    @GameTest
    public void aTableLaysItsMealOnceTheDrinkIsSetDown(TestContext context) {
        ServerWorld world = context.getWorld();
        List<BlockPos> row = plates(context, 1, me("pork_pie"), me("pickles"), Items.BREAD);
        context.assertFalse(LaidMeals.of(world).isLaid(row.get(0)), "no drink, no meal");
        drink(context, 1, "bree_beer");
        context.assertTrue(row.stream().allMatch(LaidMeals.of(world)::isLaid), "the Bree Supper is laid");
        if (world.getBlockEntity(row.get(1)) instanceof PlateBlockEntity plate) plate.setStack(ItemStack.EMPTY);
        context.assertFalse(LaidMeals.of(world).isLaid(row.get(0)), "taking a dish away unlays it");
        context.complete();
    }

    @GameTest
    public void servingsCountDownAndTheLastClearsTheTable(TestContext context) {
        ServerWorld world = context.getWorld();
        List<BlockPos> row = plates(context, 1, me("pork_pie"), me("pickles"), Items.BREAD);
        drink(context, 1, "bree_beer");
        ServerPlayerEntity eater = context.createMockCreativeServerPlayerInWorld();
        context.assertTrue(TableEvents.SERVE.invoker().serve(world, row.get(0), eater), "the first serving is taken");
        context.assertFalse(emptyPlate(world, row.get(0)), "the dish stays on the plate");
        StatusEffectInstance fed = eater.getStatusEffect(Meals.WELL_FED);
        context.assertTrue(fed != null && fed.getAmplifier() == 0, "the eater is Well Fed");
        int ticks = fed.getDuration();
        context.assertTrue(TableEvents.SERVE.invoker().serve(world, row.get(1), eater), "a second bite is still served");
        context.assertTrue(eater.getStatusEffect(Meals.WELL_FED).getDuration() <= ticks, "but gives no more Well Fed");
        context.assertTrue(TableEvents.SERVE.invoker().serve(world, row.get(2), eater), "the third serving");
        context.assertTrue(TableEvents.SERVE.invoker().serve(world, row.get(0), eater), "the last serving");
        context.assertTrue(row.stream().allMatch(pos -> emptyPlate(world, pos)), "clears the whole table");
        context.assertFalse(LaidMeals.of(world).isLaid(row.get(0)), "and the meal is done");
        context.complete();
    }

    @GameTest
    public void fellowsAtAFeastRaiseEachOtherToWellFedTwo(TestContext context) {
        ServerWorld world = context.getWorld();
        List<BlockPos> row = plates(context, 1, me("cold_chicken_and_pickles"), me("mince_pie"), me("buttered_scones"), me("seed_cake"));
        drink(context, 1, "red_wine");
        ServerPlayerEntity a = context.createMockCreativeServerPlayerInWorld();
        ServerPlayerEntity b = context.createMockCreativeServerPlayerInWorld();
        FellowshipBook book = Fellowships.book();
        book.invite(a.getUuid(), "a", b.getUuid(), Fellowships.now());
        book.accept(b.getUuid(), "b", a.getUuid(), Fellowships.now());
        try {
            TableEvents.SERVE.invoker().serve(world, row.get(0), a);
            context.assertEquals(WellFed.LEVEL_ONE, a.getStatusEffect(Meals.WELL_FED).getAmplifier(), "alone at the feast, Well Fed I");
            TableEvents.SERVE.invoker().serve(world, row.get(1), b);
            context.assertEquals(WellFed.LEVEL_TWO, b.getStatusEffect(Meals.WELL_FED).getAmplifier(), "a fellow joins: Well Fed II");
            context.assertEquals(WellFed.LEVEL_TWO, a.getStatusEffect(Meals.WELL_FED).getAmplifier(), "and the first eater is raised too");
        } finally {
            book.leave(a.getUuid());
            book.leave(b.getUuid());
        }
        context.complete();
    }

    @GameTest
    public void aPairedDishAfterItsDrinkGivesAShortWellFed(TestContext context) {
        ServerPlayerEntity eater = context.createMockCreativeServerPlayerInWorld();
        Pairings.ate(eater, new ItemStack(me("pork_pie")));
        context.assertFalse(eater.hasStatusEffect(Meals.WELL_FED), "no drink first, no bonus");
        TableEvents.DRANK.invoker().drank(eater, ALE);
        Pairings.ate(eater, new ItemStack(Items.BREAD));
        context.assertFalse(eater.hasStatusEffect(Meals.WELL_FED), "bread doesn't pair with ale");
        Pairings.ate(eater, new ItemStack(me("pork_pie")));
        context.assertTrue(eater.hasStatusEffect(Meals.WELL_FED), "ale then pork pie does");
        context.complete();
    }

    @GameTest
    public void tableFareComesBackOffAPlateOutsideAMeal(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos plate = plates(context, 1, Items.HONEYCOMB).getFirst();
        ServerPlayerEntity player = context.createMockCreativeServerPlayerInWorld();
        BlockState state = world.getBlockState(plate);
        state.onUse(world, player, new BlockHitResult(plate.toCenterPos(), Direction.UP, plate, false));
        context.assertTrue(emptyPlate(world, plate), "the honeycomb leaves the plate");
        context.assertTrue(player.getInventory().count(Items.HONEYCOMB) == 1, "and comes back to the player");
        context.complete();
    }

    private static int nutritionOn(ServerWorld world, List<BlockPos> row) {
        int total = 0;
        for (BlockPos pos : row) {
            if (world.getBlockEntity(pos) instanceof PlateBlockEntity plate && plate.getStack() != null) {
                FoodComponent food = plate.getStack().get(DataComponentTypes.FOOD);
                if (food != null) total += food.nutrition();
            }
        }
        return total;
    }

    @GameTest
    public void eachServingTakesFromTheTableAndNeverAddsFood(TestContext context) {
        ServerWorld world = context.getWorld();
        List<BlockPos> row = plates(context, 1, me("pork_pie"), me("pickles"), Items.BREAD);
        drink(context, 1, "bree_beer");
        ServerPlayerEntity eater = context.createMockCreativeServerPlayerInWorld();
        int before = nutritionOn(world, row);
        TableEvents.SERVE.invoker().serve(world, row.get(0), eater);
        int after = nutritionOn(world, row);
        context.assertTrue(after < before && after > 0, "a serving takes part of the food on the table");
        context.assertTrue(row.stream().allMatch(pos -> world.getBlockEntity(pos) instanceof PlateBlockEntity plate
            && plate.getStack().get(Meals.MEAL_SHARE) != null), "every dish carries the meal's count");
        context.complete();
    }

    @GameTest
    public void takingADishAndSettingItBackGivesNoNewServings(TestContext context) {
        ServerWorld world = context.getWorld();
        List<BlockPos> row = plates(context, 1, me("pork_pie"), me("pickles"), Items.BREAD);
        drink(context, 1, "bree_beer");
        ServerPlayerEntity eater = context.createMockCreativeServerPlayerInWorld();
        TableEvents.SERVE.invoker().serve(world, row.get(0), eater);
        TableEvents.SERVE.invoker().serve(world, row.get(0), eater);
        PlateBlockEntity plate = (PlateBlockEntity) world.getBlockEntity(row.get(1));
        ItemStack taken = plate.getStack().copy();
        plate.setStack(ItemStack.EMPTY);
        context.assertFalse(LaidMeals.of(world).isLaid(row.get(0)), "taking a dish unlays the meal");
        plate.setStack(taken);
        context.assertTrue(LaidMeals.of(world).isLaid(row.get(0)), "setting it back lays it again");
        context.assertEquals(2, LaidMeals.of(world).at(row.get(0)).map(LaidMeal::servingsLeft).orElse(-1), "with only the servings it had left");
        TableEvents.SERVE.invoker().serve(world, row.get(0), eater);
        TableEvents.SERVE.invoker().serve(world, row.get(0), eater);
        context.assertTrue(row.stream().allMatch(pos -> emptyPlate(world, pos)), "four servings in all clear the table");
        context.complete();
    }

    @GameTest
    public void aFullEaterCannotTakeServingsFromTableFare(TestContext context) {
        ServerWorld world = context.getWorld();
        List<BlockPos> row = plates(context, 1, Items.BREAD, Items.HONEY_BOTTLE, me("clotted_cream"), Items.HONEYCOMB);
        drink(context, 1, "milk");
        context.assertTrue(LaidMeals.of(world).isLaid(row.get(3)), "Bombadil's Table is laid");
        ServerPlayerEntity full = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "full_eater"));
        full.getHungerManager().setFoodLevel(20);
        BlockPos fare = row.get(3);
        world.getBlockState(fare).onUse(world, full, new BlockHitResult(fare.toCenterPos(), Direction.UP, fare, false));
        context.assertEquals(4, LaidMeals.of(world).at(fare).map(LaidMeal::servingsLeft).orElse(-1), "no serving is taken");
        context.assertFalse(emptyPlate(world, fare), "and the honeycomb stays with the meal");
        context.assertFalse(full.hasStatusEffect(Meals.WELL_FED), "nor is the full eater Well Fed");
        context.complete();
    }

    @GameTest
    public void breakingAPlateUnlaysTheMeal(TestContext context) {
        ServerWorld world = context.getWorld();
        List<BlockPos> row = plates(context, 1, me("pork_pie"), me("pickles"), Items.BREAD);
        drink(context, 1, "bree_beer");
        context.assertTrue(LaidMeals.of(world).isLaid(row.get(2)), "laid");
        world.setBlockState(row.get(1), Blocks.AIR.getDefaultState());
        context.assertFalse(LaidMeals.of(world).isLaid(row.get(2)), "a broken plate unlays it");
        context.complete();
    }

    @GameTest
    public void laidMealsSaveWithTheirVersion(TestContext context) {
        LaidMeals laid = new LaidMeals();
        laid.lay(new LaidMeal(MiddleEarth.id("bree_supper"), List.of(new BlockPos(4, 5, 6)), 2, List.of(), false), lead -> false);
        var json = LaidMeals.CODEC.encodeStart(JsonOps.INSTANCE, laid).getOrThrow();
        context.assertTrue(json.getAsJsonObject().has("version"), "the save carries a version");
        LaidMeals back = LaidMeals.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        context.assertEquals(2, back.at(new BlockPos(4, 5, 6)).map(LaidMeal::servingsLeft).orElse(-1), "and reads back");
        context.complete();
    }

    @GameTest
    public void aLaidMealSaveWithoutAVersionStillLoads(TestContext context) {
        LaidMeals laid = new LaidMeals();
        laid.lay(new LaidMeal(MiddleEarth.id("bree_supper"), List.of(new BlockPos(4, 5, 6)), 2, List.of(), false), lead -> false);
        var json = LaidMeals.CODEC.encodeStart(JsonOps.INSTANCE, laid).getOrThrow().getAsJsonObject();
        json.remove("version");
        LaidMeals back = LaidMeals.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        context.assertEquals(2, back.at(new BlockPos(4, 5, 6)).map(LaidMeal::servingsLeft).orElse(-1), "an old save reads");
        context.complete();
    }

    @GameTest
    public void tableFareLeftAfterAMealCarriesNoCount(TestContext context) {
        ServerWorld world = context.getWorld();
        List<BlockPos> row = plates(context, 1, Items.BREAD, Items.HONEY_BOTTLE, me("clotted_cream"), Items.HONEYCOMB);
        drink(context, 1, "milk");
        ServerPlayerEntity eater = context.createMockCreativeServerPlayerInWorld();
        for (int serving = 0; serving < 4; serving++) TableEvents.SERVE.invoker().serve(world, row.get(0), eater);
        PlateBlockEntity fare = (PlateBlockEntity) world.getBlockEntity(row.get(3));
        context.assertTrue(fare.getStack().isOf(Items.HONEYCOMB), "the honeycomb stays once the meal is eaten");
        context.assertFalse(fare.getStack().contains(Meals.MEAL_SHARE), "and carries no count into the next meal");
        context.complete();
    }

    @GameTest
    public void aPartEatenDishIsRefusedByRecipesAndThePot(TestContext context) {
        ItemStack bread = new ItemStack(Items.BREAD);
        bread.set(Meals.MEAL_SHARE, new MealShare(2, List.of()));
        context.assertTrue(MealShare.partEaten(bread), "a stamped dish is part-eaten");
        context.assertFalse(Ingredient.ofItem(Items.BREAD).test(bread), "no ingredient takes it");
        context.assertFalse(CookPot.accepts(bread, context.getWorld()), "nor does the cooking pot");
        context.assertTrue(CookPot.accepts(new ItemStack(Items.BREAD), context.getWorld()), "while a fresh one goes in");
        context.complete();
    }

    @GameTest
    public void eatersADishCarriesLapseAfterADay(TestContext context) {
        UUID early = UUID.randomUUID();
        UUID late = UUID.randomUUID();
        ItemStack dish = new ItemStack(Items.BREAD);
        dish.set(Meals.MEAL_SHARE, new MealShare(3, List.of(new Eater(early, 0), new Eater(late, 20000))));
        MealShare carried = MealTables.carried(List.of(dish), 4, 30000);
        context.assertEquals(3, carried.servingsLeft(), "the count carries");
        context.assertTrue(carried.eaters().size() == 1 && carried.eaters().getFirst().id().equals(late), "only the last day's eaters do");
        context.complete();
    }
}

package net.sevenstars.middleearth.features.meals;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.FoodComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.world.event.GameEvent;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.common.food.TablePlace;
import net.sevenstars.middleearth.features.cooking.brew.BrewContents;
import net.sevenstars.middleearth.features.meals.LaidMeals.Eater;
import net.sevenstars.middleearth.features.meals.LaidMeals.LaidMeal;
import net.sevenstars.middleearth.features.world.fellowship.Fellowships;
import net.sevenstars.middleearth.item.DataComponentTypesME;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Laying and serving meals. When a table place changes, the places within {@link #REACH} blocks on the same level are
 * read (loaded chunks only) and matched against the meal data. Each serving feeds the eater a share of the food that
 * stands on the table: every dish gives up an even part of what it has left, so a meal never makes food from nothing,
 * and the dishes carry a {@link MealShare} stamp so moving them can't reset the count. The last serving clears the
 * table. Runs on the server thread, on events only.
 */
public final class MealTables {
    /** Places count when they lie within this many blocks of the one that changed, on the same level: a 5x5 table. */
    static final int REACH = 2;
    /** Fellowship members who eat from one feast within this time raise each other to Well Fed II. */
    static final long FEAST_TOGETHER_TICKS = 5 * 60 * 20;
    /** A meal with a drink standing for every serving gives this much more Well Fed. */
    static final float TOASTED_BONUS = 1.5F;
    /** Eaters a dish carries count for this long, one in-game day; after that they may be Well Fed from it again. */
    static final long EATERS_KEPT_TICKS = 24000;
    private static final double ANNOUNCE_RANGE = 8;
    private static final String LAID_KEY = "meal." + MiddleEarth.MOD_ID + ".laid";

    private MealTables() {
    }

    /** Something on a table changed: a dish taken from a laid meal unlays it, then the table is checked for a new meal. */
    static void changed(ServerWorld world, BlockPos pos) {
        LaidMeals laid = LaidMeals.of(world);
        laid.at(pos).ifPresent(laid::remove);
        if (world.getBlockEntity(pos) instanceof TablePlace) tryLay(world, pos, laid);
    }

    /** A table place's block is gone; any meal it was part of is unlaid. */
    static void removed(ServerWorld world, BlockPos pos) {
        LaidMeals laid = LaidMeals.of(world);
        laid.at(pos).ifPresent(laid::remove);
    }

    static boolean holds(ServerWorld world, BlockPos pos) {
        return LaidMeals.of(world).isLaid(pos);
    }

    /** A player eats from a table place; true when a meal fed them its share (the block then only re-syncs). */
    static boolean serve(ServerWorld world, BlockPos pos, ServerPlayerEntity player) {
        LaidMeals laid = LaidMeals.of(world);
        Optional<LaidMeal> found = laid.at(pos);
        if (found.isEmpty()) return false;
        LaidMeal meal = found.get();
        Optional<Meal> data = meal(world, meal.meal());
        List<TablePlace> places = places(world, meal);
        int left = Math.min(meal.servingsLeft(), data.map(Meal::servings).orElse(0));
        if (data.isEmpty() || places.isEmpty() || left <= 0) {
            laid.remove(meal);
            return false;
        }
        feedShare(world, pos, player, places, left);
        boolean firstTime = !meal.ate(player.getUuid());
        LaidMeal served = new LaidMeal(meal.meal(), meal.places(), left, meal.eaters(), meal.toasted()).served(player.getUuid(), world.getTime());
        if (firstTime) wellFed(world, player, data.get(), served);
        if (served.servingsLeft() > 0) {
            laid.update(served);
            stamp(places, served.share());
        } else {
            laid.remove(served);
            stamp(places, null);
            places.forEach(TablePlace::clearTable);
        }
        return true;
    }

    /** Each dish gives up an even part of the food it has left; the last serving takes all of it. */
    private static void feedShare(ServerWorld world, BlockPos pos, ServerPlayerEntity player, List<TablePlace> places, int left) {
        int nutrition = 0;
        float saturation = 0;
        for (TablePlace place : places) {
            for (ItemStack dish : place.tableDishes()) {
                FoodComponent food = dish.get(DataComponentTypes.FOOD);
                if (food == null) continue;
                int takeNutrition = left == 1 ? food.nutrition() : food.nutrition() / left;
                float takeSaturation = food.saturation() / left;
                nutrition += takeNutrition;
                saturation += takeSaturation;
                dish.set(DataComponentTypes.FOOD, new FoodComponent(food.nutrition() - takeNutrition, food.saturation() - takeSaturation, food.canAlwaysEat()));
            }
        }
        // eat() takes absolute saturation, unlike add(), which takes a modifier
        player.getHungerManager().eat(new FoodComponent(nutrition, saturation, false));
        world.playSound(null, pos, SoundEvents.ENTITY_GENERIC_EAT.value(), SoundCategory.PLAYERS, 0.8F, 1.0F);
        world.emitGameEvent(player, GameEvent.EAT, pos);
    }

    /** Stamps the dishes with the meal's count, or strips the stamp when {@code share} is null. */
    private static void stamp(List<TablePlace> places, @Nullable MealShare share) {
        for (TablePlace place : places) {
            place.tableDishes().forEach(dish -> dish.set(Meals.MEAL_SHARE, share));
            place.tableTouched();
        }
    }

    private static void wellFed(ServerWorld world, ServerPlayerEntity player, Meal meal, LaidMeal served) {
        int seconds = served.toasted() ? Math.round(meal.wellFedSeconds() * TOASTED_BONUS) : meal.wellFedSeconds();
        List<ServerPlayerEntity> together = meal.feast() ? fellowsWhoAte(world, player, served) : List.of();
        WellFed.grant(player, Meals.WELL_FED, seconds, together.isEmpty() ? WellFed.LEVEL_ONE : WellFed.LEVEL_TWO);
        together.forEach(fellow -> WellFed.raise(fellow, Meals.WELL_FED));
    }

    private static List<ServerPlayerEntity> fellowsWhoAte(ServerWorld world, ServerPlayerEntity player, LaidMeal served) {
        List<ServerPlayerEntity> fellows = new ArrayList<>();
        for (Eater eater : served.eaters()) {
            if (eater.id().equals(player.getUuid()) || world.getTime() - eater.tick() > FEAST_TOGETHER_TICKS) continue;
            if (!Fellowships.sameFellowship(player.getUuid(), eater.id())) continue;
            ServerPlayerEntity fellow = world.getServer().getPlayerManager().getPlayer(eater.id());
            if (fellow != null) fellows.add(fellow);
        }
        return fellows;
    }

    private static void tryLay(ServerWorld world, BlockPos center, LaidMeals laid) {
        List<ItemStack> dishes = new ArrayList<>();
        List<BlockPos> dishAt = new ArrayList<>();
        List<ItemStack> vessels = new ArrayList<>();
        readTable(world, center, laid, dishes, dishAt, vessels);
        if (dishes.size() < Meal.MIN_DISHES || vessels.isEmpty()) return;
        List<Identifier> drinks = vessels.stream().map(MealTables::brewOf).flatMap(Optional::stream).toList();
        world.getRegistryManager().getOptional(Meals.MEAL).ifPresent(meals ->
            MealMatcher.find(meals.streamEntries().toList(), RegistryEntry::value, dishes, drinks).ifPresent(match -> {
                Meal meal = match.meal().value();
                Set<BlockPos> places = new LinkedHashSet<>();
                List<ItemStack> used = new ArrayList<>();
                for (int index : match.dishIndex()) {
                    places.add(dishAt.get(index));
                    used.add(dishes.get(index));
                }
                MealShare carried = carried(used, meal.servings(), world.getTime());
                if (carried.servingsLeft() <= 0) return;
                boolean toasted = drinks.stream().filter(meal::takes).count() >= meal.servings();
                Identifier id = match.meal().registryKey().getValue();
                laid.lay(new LaidMeal(id, List.copyOf(places), carried.servingsLeft(), carried.eaters(), toasted), lead -> !loaded(world, lead));
                announce(world, center, meal);
            }));
    }

    /**
     * What the dishes bring from an earlier laying: the fewest servings any of them has left, and everyone who ate in
     * the last in-game day.
     */
    public static MealShare carried(List<ItemStack> dishes, int servings, long now) {
        int left = servings;
        Map<UUID, Eater> eaters = new LinkedHashMap<>();
        for (ItemStack dish : dishes) {
            MealShare share = dish.get(Meals.MEAL_SHARE);
            if (share == null) continue;
            left = Math.min(left, share.servingsLeft());
            share.eaters().stream().filter(eater -> now - eater.tick() <= EATERS_KEPT_TICKS).forEach(eater -> eaters.merge(eater.id(), eater, (a, b) -> a.tick() >= b.tick() ? a : b));
        }
        List<Eater> all = List.copyOf(eaters.values());
        return new MealShare(left, all.size() > Meal.MAX_SERVINGS ? all.subList(0, Meal.MAX_SERVINGS) : all);
    }

    private static void readTable(ServerWorld world, BlockPos center, LaidMeals laid, List<ItemStack> dishes, List<BlockPos> dishAt, List<ItemStack> vessels) {
        BlockPos.Mutable at = new BlockPos.Mutable();
        for (int dx = -REACH; dx <= REACH; dx++) {
            for (int dz = -REACH; dz <= REACH; dz++) {
                at.set(center.getX() + dx, center.getY(), center.getZ() + dz);
                if (!loaded(world, at)) continue;
                BlockEntity entity = world.getBlockEntity(at);
                if (!(entity instanceof TablePlace place)) continue;
                vessels.addAll(place.tableDrinks());
                if (laid.isLaid(at)) continue;
                for (ItemStack dish : place.tableDishes()) {
                    dishes.add(dish);
                    dishAt.add(at.toImmutable());
                }
            }
        }
    }

    private static boolean loaded(ServerWorld world, BlockPos pos) {
        return world.isChunkLoaded(ChunkSectionPos.getSectionCoord(pos.getX()), ChunkSectionPos.getSectionCoord(pos.getZ()));
    }

    private static Optional<Identifier> brewOf(ItemStack vessel) {
        BrewContents drink = vessel.get(DataComponentTypesME.BREW);
        return drink == null ? Optional.empty() : Optional.of(drink.brew());
    }

    /** The meal's places, or none when any of them is gone, unloaded or emptied. */
    private static List<TablePlace> places(ServerWorld world, LaidMeal meal) {
        List<TablePlace> places = new ArrayList<>();
        for (BlockPos pos : meal.places()) {
            if (!loaded(world, pos) || !(world.getBlockEntity(pos) instanceof TablePlace place) || place.tableDishes().isEmpty()) return List.of();
            places.add(place);
        }
        return places;
    }

    private static Optional<Meal> meal(ServerWorld world, Identifier id) {
        return world.getRegistryManager().getOptional(Meals.MEAL).flatMap(meals -> meals.getOptionalValue(RegistryKey.of(Meals.MEAL, id)));
    }

    private static void announce(ServerWorld world, BlockPos pos, Meal meal) {
        world.playSound(null, pos, SoundEvents.BLOCK_WOOL_PLACE, SoundCategory.BLOCKS, 0.6F, 1.2F);
        world.spawnParticles(ParticleTypes.POOF, pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, 6, 0.6, 0.1, 0.6, 0.01);
        Text line = Text.translatable(LAID_KEY, Text.translatable(meal.name()));
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (player.squaredDistanceTo(pos.toCenterPos()) <= ANNOUNCE_RANGE * ANNOUNCE_RANGE) player.sendMessage(line, true);
        }
    }
}

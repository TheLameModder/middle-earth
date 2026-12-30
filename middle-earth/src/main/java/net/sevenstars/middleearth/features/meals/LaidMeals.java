package net.sevenstars.middleearth.features.meals;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.Uuids;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.PersistentState;
import net.minecraft.world.PersistentStateType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * The meals laid in one world, saved with it. Each meal is keyed by its first place; a second map, rebuilt on load,
 * finds a meal from any of its places. The count is capped: meals whose places are in unloaded chunks go first, then
 * the oldest, so meals whose plates vanished without anyone touching them can't pile up.
 */
public final class LaidMeals extends PersistentState {
    public static final int MAX_LAID = 4096;
    private static final int FORMAT_VERSION = 1;
    // what a save written before the version was stored is read as
    private static final int FIRST_VERSION = 1;

    /** Who ate from a meal, and on which world tick. */
    public record Eater(UUID id, long tick) {
        public static final Codec<Eater> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Uuids.CODEC.fieldOf("id").forGetter(Eater::id),
            Codec.LONG.fieldOf("tick").forGetter(Eater::tick)
        ).apply(instance, Eater::new));
    }

    /** A laid meal: its places (dish positions), the servings left, who has eaten, and whether a drink stands for every serving. */
    public record LaidMeal(Identifier meal, List<BlockPos> places, int servingsLeft, List<Eater> eaters, boolean toasted) {
        public static final Codec<LaidMeal> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Identifier.CODEC.fieldOf("meal").forGetter(LaidMeal::meal),
            BlockPos.CODEC.listOf().fieldOf("places").forGetter(LaidMeal::places),
            Codec.intRange(0, Meal.MAX_SERVINGS).fieldOf("servings_left").forGetter(LaidMeal::servingsLeft),
            Codec.list(Eater.CODEC, 0, Meal.MAX_SERVINGS).optionalFieldOf("eaters", List.of()).forGetter(LaidMeal::eaters),
            Codec.BOOL.optionalFieldOf("toasted", false).forGetter(LaidMeal::toasted)
        ).apply(instance, LaidMeal::new));

        BlockPos lead() {
            return places.getFirst();
        }

        boolean ate(UUID player) {
            return eaters.stream().anyMatch(eater -> eater.id().equals(player));
        }

        LaidMeal served(UUID player, long tick) {
            List<Eater> next = new ArrayList<>(eaters);
            if (!ate(player)) next.add(new Eater(player, tick));
            if (next.size() > Meal.MAX_SERVINGS) next.removeFirst();
            return new LaidMeal(meal, places, servingsLeft - 1, List.copyOf(next), toasted);
        }

        MealShare share() {
            return new MealShare(servingsLeft, eaters);
        }
    }

    private record Saved(int version, List<LaidMeal> meals) {
        static final Codec<Saved> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            // always written: a defaulted optional field would be left out whenever it equals the default
            Codec.INT.optionalFieldOf("version").xmap(version -> version.orElse(FIRST_VERSION), Optional::of)
                .forGetter(Saved::version),
            LaidMeal.CODEC.listOf().optionalFieldOf("meals", List.of()).forGetter(Saved::meals)
        ).apply(instance, Saved::new));
    }

    public static final Codec<LaidMeals> CODEC = Saved.CODEC.xmap(saved -> new LaidMeals(saved.meals()),
        laid -> new Saved(FORMAT_VERSION, List.copyOf(laid.byLead.values())));
    private static final PersistentStateType<LaidMeals> TYPE = new PersistentStateType<>("middle_earth_laid_meals", LaidMeals::new, CODEC, null);

    private final Map<BlockPos, LaidMeal> byLead = new LinkedHashMap<>();
    private final Map<BlockPos, BlockPos> leadOf = new HashMap<>();

    public LaidMeals() {
    }

    private LaidMeals(List<LaidMeal> saved) {
        saved.stream().filter(laid -> !laid.places().isEmpty()).forEach(this::index);
    }

    public static LaidMeals of(ServerWorld world) {
        return world.getPersistentStateManager().getOrCreate(TYPE);
    }

    public Optional<LaidMeal> at(BlockPos pos) {
        BlockPos lead = leadOf.get(pos);
        return lead == null ? Optional.empty() : Optional.ofNullable(byLead.get(lead));
    }

    public boolean isLaid(BlockPos pos) {
        return leadOf.containsKey(pos);
    }

    /** Lays a meal; past the cap, meals whose lead place {@code unloaded} reports are dropped before the oldest. */
    public void lay(LaidMeal laid, Predicate<BlockPos> unloaded) {
        if (laid.places().isEmpty()) throw new IllegalArgumentException("A laid meal needs at least one place");
        laid.places().forEach(pos -> at(pos).ifPresent(this::remove));
        index(laid);
        trim(unloaded);
        markDirty();
    }

    public void update(LaidMeal laid) {
        if (!byLead.containsKey(laid.lead())) return;
        byLead.put(laid.lead(), laid);
        markDirty();
    }

    public void remove(LaidMeal laid) {
        if (byLead.remove(laid.lead()) == null) return;
        laid.places().forEach(leadOf::remove);
        markDirty();
    }

    public int size() {
        return byLead.size();
    }

    private void index(LaidMeal laid) {
        BlockPos lead = laid.lead().toImmutable();
        byLead.put(lead, laid);
        laid.places().forEach(pos -> leadOf.put(pos.toImmutable(), lead));
    }

    private void trim(Predicate<BlockPos> unloaded) {
        drop(unloaded);
        drop(lead -> true);
    }

    private void drop(Predicate<BlockPos> which) {
        Iterator<LaidMeal> oldest = byLead.values().iterator();
        while (byLead.size() > MAX_LAID && oldest.hasNext()) {
            LaidMeal laid = oldest.next();
            if (!which.test(laid.lead())) continue;
            oldest.remove();
            laid.places().forEach(leadOf::remove);
        }
    }
}

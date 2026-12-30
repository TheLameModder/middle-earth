package net.sevenstars.middleearth.features.npcs.routine;

import com.mojang.serialization.Codec;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.StringIdentifiable;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * What a worker has left to burn at a heated station. An oven burns planks split from a log, a forge coal or charcoal,
 * one piece lasting several orders; a worker fetches a piece from the nearest store only when nothing is left.
 * A hearth is already a fire and burns nothing. Kept on the worker and saved with it, so a reload doesn't refill it.
 */
public final class StationFuel {
    public enum Fuel implements StringIdentifiable {
        WOOD("oven", item -> item.getDefaultStack().isIn(ItemTags.LOGS), 4),
        // Not logs, or the smiths would burn the timber store. One coal smelts eight, as in a furnace
        COAL("forge", item -> item == Items.COAL || item == Items.CHARCOAL, 8);

        public static final Codec<Fuel> CODEC = StringIdentifiable.createCodec(Fuel::values);

        public final String station;
        public final Predicate<Item> burns;
        public final int orders;

        Fuel(String station, Predicate<Item> burns, int orders) {
            this.station = station;
            this.burns = burns;
            this.orders = orders;
        }

        @Override
        public String asString() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final Codec<StationFuel> CODEC = Codec.unboundedMap(Fuel.CODEC, Codec.INT).xmap(StationFuel::new, fuel -> fuel.left);

    private final Map<Fuel, Integer> left = new EnumMap<>(Fuel.class);

    public StationFuel() {
    }

    private StationFuel(Map<Fuel, Integer> saved) {
        saved.forEach((fuel, orders) -> {
            if(orders > 0)
                left.put(fuel, orders);
        });
    }

    public int left(Fuel fuel) {
        return left.getOrDefault(fuel, 0);
    }

    public boolean needsFetch(Fuel fuel) {
        return left(fuel) == 0;
    }

    public void stoke(Fuel fuel) {
        left.put(fuel, left(fuel) + fuel.orders);
    }

    public void burn(Fuel fuel) {
        if(left(fuel) > 0)
            left.put(fuel, left(fuel) - 1);
    }

    // The one rule for a station with nothing to burn: a forge goes ahead as if fired, until settlements make their own fuel
    public static boolean firesWithoutFuel(Fuel fuel) {
        return fuel == Fuel.COAL;
    }

    // A worker that can't reach its fuel goes on to the station when the station works unfired, else gives the order up
    public static boolean skipsUnreachable(Fuel fuel) {
        return firesWithoutFuel(fuel);
    }

    public static @Nullable BlockPos source(List<SiteStock.Holding> held, BlockPos near, Fuel fuel) {
        return source(held, near, fuel, Set.of());
    }

    /** The nearest store holding the fuel, leaving out stores the worker couldn't reach lately. */
    public static @Nullable BlockPos source(List<SiteStock.Holding> held, BlockPos near, Fuel fuel, Set<BlockPos> unreachable) {
        SiteStock.Holding best = SiteStock.nearest(held, near, fuel.burns, 1, unreachable);
        return best == null ? null : best.place();
    }
}

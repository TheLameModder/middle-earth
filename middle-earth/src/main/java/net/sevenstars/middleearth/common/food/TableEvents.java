package net.sevenstars.middleearth.common.food;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Item;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.sevenstars.middleearth.MiddleEarth;

/**
 * Hooks between the blocks that hold food and drink on a table (plates, set bowls, set-down vessels) and the systems
 * that read them, so neither side reaches into the other's internals. All events fire on the server thread only.
 */
public final class TableEvents {
    /** Items a plate holds as table fare even though they aren't food (honeycomb, butter). */
    public static final TagKey<Item> TABLE_FARE = TagKey.of(RegistryKeys.ITEM, MiddleEarth.id("table_fare"));

    /** The contents of a table place changed: something set down, eaten, drunk or taken away. */
    public static final Event<Changed> CHANGED = EventFactory.createArrayBacked(Changed.class, listeners -> (world, pos) -> {
        for (Changed listener : listeners) listener.changed(world, pos);
    });

    /** A table place's block is gone (broken, replaced or exploded). */
    public static final Event<Changed> REMOVED = EventFactory.createArrayBacked(Changed.class, listeners -> (world, pos) -> {
        for (Changed listener : listeners) listener.changed(world, pos);
    });

    /** Whether a laid meal holds this place, so what stands there stays until the meal is done. */
    public static final Event<Holds> HOLDS = EventFactory.createArrayBacked(Holds.class, listeners -> (world, pos) -> {
        for (Holds listener : listeners) if (listener.holds(world, pos)) return true;
        return false;
    });

    /**
     * A player eats from a table place. A listener returning true has fed them their share itself and kept the table
     * in order; the block then only re-syncs what it shows.
     */
    public static final Event<Serve> SERVE = EventFactory.createArrayBacked(Serve.class, listeners -> (world, pos, player) -> {
        boolean served = false;
        for (Serve listener : listeners) served |= listener.serve(world, pos, player);
        return served;
    });

    /** Someone finished a drink of the given brew. */
    public static final Event<Drank> DRANK = EventFactory.createArrayBacked(Drank.class, listeners -> (drinker, brew) -> {
        for (Drank listener : listeners) listener.drank(drinker, brew);
    });

    private TableEvents() {
    }

    @FunctionalInterface
    public interface Changed {
        void changed(ServerWorld world, BlockPos pos);
    }

    @FunctionalInterface
    public interface Serve {
        boolean serve(ServerWorld world, BlockPos pos, ServerPlayerEntity player);
    }

    @FunctionalInterface
    public interface Holds {
        boolean holds(ServerWorld world, BlockPos pos);
    }

    @FunctionalInterface
    public interface Drank {
        void drank(LivingEntity drinker, Identifier brew);
    }
}

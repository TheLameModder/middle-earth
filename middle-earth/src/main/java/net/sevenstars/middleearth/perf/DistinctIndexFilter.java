package net.sevenstars.middleearth.perf;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.util.collection.PaletteStorage;
import net.minecraft.world.chunk.Palette;

import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * Passes each palette index below 64 on once, in first-seen order, during a storage walk; larger ones pass through for
 * the caller's own set to sort out. One filter per thread is reused, so the walk allocates nothing; a walk started
 * inside another walk on the same thread gets a filter of its own.
 */
public final class DistinctIndexFilter implements IntConsumer {
    private static final ThreadLocal<DistinctIndexFilter> FILTER = ThreadLocal.withInitial(DistinctIndexFilter::new);
    private static final ThreadLocal<ValueFeeder> FEEDER = ThreadLocal.withInitial(ValueFeeder::new);

    private IntConsumer target;
    private long seen;

    private DistinctIndexFilter() {
    }

    /** walk is the wrapped call to the storage's own forEach. */
    public static void forEachDistinct(PaletteStorage storage, IntConsumer add, Operation<Void> walk) {
        DistinctIndexFilter filter = FILTER.get();
        if (filter.target != null) filter = new DistinctIndexFilter();
        filter.target = add;
        filter.seen = 0;
        try {
            walk.call(storage, filter);
        } finally {
            filter.target = null;
        }
    }

    /**
     * Each distinct value of the palette once, in the order its index first appears; the same values in the same order
     * as vanilla's forEachValue. An index of 64 or more can repeat, as there; callers that collect into a set don't mind.
     */
    public static void forEachDistinctValue(PaletteStorage storage, Palette<Object> palette, Consumer<Object> action) {
        ValueFeeder feeder = FEEDER.get();
        if (feeder.action != null) feeder = new ValueFeeder();
        feeder.palette = palette;
        feeder.action = action;
        DistinctIndexFilter filter = FILTER.get();
        if (filter.target != null) filter = new DistinctIndexFilter();
        filter.target = feeder;
        filter.seen = 0;
        try {
            storage.forEach(filter);
        } finally {
            filter.target = null;
            feeder.action = null;
            feeder.palette = null;
        }
    }

    private static final class ValueFeeder implements IntConsumer {
        Palette<Object> palette;
        Consumer<Object> action;

        @Override
        public void accept(int index) {
            action.accept(palette.get(index));
        }
    }

    @Override
    public void accept(int index) {
        if (index >= 64) {
            target.accept(index);
        } else if ((seen & (1L << index)) == 0) {
            seen |= 1L << index;
            target.accept(index);
        }
    }
}

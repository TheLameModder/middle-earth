package net.sevenstars.middleearth.features.storage.goods;

/**
 * The goods boxes' arithmetic, all from the stored count: how much a box holds, which fill step it shows and the
 * level a comparator reads. Pure, so it is unit tested without a world.
 */
public final class GoodsBoxRules {
    // a comparator reads 1 for the first item and 15 only when the box is full
    private static final int COMPARATOR_SPAN = 14;

    private GoodsBoxRules() {
    }

    public static int capacity(int stacks, int maxCount) {
        return stacks * maxCount;
    }

    /** 0 when empty, otherwise ceil(steps * count / capacity), so a single item already shows the first step. */
    public static int step(int count, int capacity, int steps) {
        if (count <= 0 || capacity <= 0) return 0;
        return (int) Math.min(steps, ((long) steps * count + capacity - 1) / capacity);
    }

    /** 0 when empty, otherwise 1 + floor(14 * count / capacity). */
    public static int comparator(int count, int capacity) {
        if (count <= 0 || capacity <= 0) return 0;
        return 1 + (int) Math.min(COMPARATOR_SPAN, (long) COMPARATOR_SPAN * count / capacity);
    }
}

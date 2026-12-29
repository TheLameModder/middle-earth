package net.sevenstars.middleearth.features.ruinworks;

/**
 * The shard arithmetic of mending, shared by the crafting grid and mending in place. A vessel of n shards is whole at
 * n; a broken one holds 1 to n - 1. Nothing here ever drops a shard: a mend that would pass n doesn't happen.
 */
public final class Mending {
    /** The fewest shards a vessel can need, and the fewest that start a pot in the grid. */
    public static final int MIN_WHOLE = 2;
    /** A grid result meaning no recipe. */
    public static final int NONE = 0;

    private Mending() {
    }

    /**
     * The shard count a grid makes: a broken vessel with {@code held} shards (0 when there is none) plus {@code added}
     * loose shards, for a vessel of {@code whole}. The result is the new count, {@code whole} for the mended vessel,
     * or {@link #NONE}. Loose shards alone make a broken vessel from 2 to whole - 1; a full set alone is left to the
     * shaped ring recipes, so the two never overlap.
     */
    public static int craft(int held, int added, int whole) {
        if (added < 1 || whole < MIN_WHOLE) return NONE;
        if (held == 0) return added >= MIN_WHOLE && added < whole ? added : NONE;
        int total = held + added;
        return held < whole && total <= whole ? total : NONE;
    }

    /** One shard set into a broken vessel in place: the new count, {@code whole} when that completes it. */
    public static int addOne(int held, int whole) {
        return Math.min(held + 1, whole);
    }

    /** The stage a broken count shows: 1 the base, up to a third; 2 the lower half, up to two thirds; 3 nearly whole. */
    public static int stage(int held, int whole) {
        return held <= whole / 3 ? 1 : held <= 2 * whole / 3 ? 2 : 3;
    }
}

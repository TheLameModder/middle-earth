package net.sevenstars.middleearth.features.generation.chunkgen.map;

/**
 * For gametests only: lets a test level lakes from scratch, watch a body being claimed and make it fail. Public only
 * because the tests live in another package; nothing in the mod calls it.
 */
public final class WaterTestHooks {
    /** Called on the thread that claims a body (before levelling it) or that waits for another thread's claim. */
    public interface Hook {
        void levelling(int bodyKey);

        void joining(int bodyKey);
    }

    private WaterTestHooks() {
    }

    public static void setHook(Hook hook) {
        StandingWater.setTestHook(hook);
    }

    /** Forgets every lake level and outlet worked out so far. */
    public static void reset() {
        StandingWater.resetForTest();
    }

    public static int cellSize() {
        return StandingWater.CELL;
    }

    /** A cell's body level, levelling its body first, or Integer.MIN_VALUE. */
    public static int levelOf(int ci, int ck) {
        return StandingWater.levelOf(ci, ck);
    }

    /** The traced outlet water at a column, or NaN. */
    public static float outletWater(int x, int z) {
        return LakeOutlets.water(x, z);
    }
}

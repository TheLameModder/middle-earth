package net.sevenstars.middleearth.features.cooking.brew;

/**
 * Where set-down vessels stand and which way they turn. Vessels are drawn at full size, one texel to a block pixel:
 * four to a block, one in each quarter, or a single large vessel in the middle. A vessel's handle is on its +z side, so
 * a quarter vessel is turned to put that side out of the block, on one of the quarter's two outer edges, and never
 * toward a neighbour. Pure arithmetic shared by the block and its renderer.
 */
public final class SetDrinksLayout {
    /** Quarter spot centres, as a share of the block, on both x and z. */
    public static final double NEAR = 0.27, FAR = 0.73;
    /** Turn steps: eight 2.5 degree steps either side of straight out (+/- 8.75), and 11.25 degree steps for a large vessel. */
    private static final float JITTER_STEP = 2.5F, JITTER_HALF = 8.75F, LARGE_STEP = 11.25F;
    private static final int BITS_PER_SLOT = 5;
    private static final int LARGE_SHIFT = 20;

    private SetDrinksLayout() {
    }

    public static double centreX(int slot) {
        return slot % 2 == 0 ? NEAR : FAR;
    }

    public static double centreZ(int slot) {
        return slot < 2 ? NEAR : FAR;
    }

    /**
     * The yaw in degrees for the vessel in a quarter, from a position hash: one bit picks the west or east edge
     * (270 or 90) or the north or south edge (180 or 0), the next three a small turn either side.
     */
    public static float quarterYaw(long seed, int slot) {
        int bits = (int) (seed >> (slot * BITS_PER_SLOT));
        float out = (bits & 1) == 0 ? (slot % 2 == 0 ? 270F : 90F) : (slot < 2 ? 180F : 0F);
        return out + ((bits >> 1) & 7) * JITTER_STEP - JITTER_HALF;
    }

    /** A large vessel stands alone in the middle, so any of 32 turns will do. */
    public static float largeYaw(long seed) {
        return ((seed >> LARGE_SHIFT) & 31) * LARGE_STEP;
    }
}

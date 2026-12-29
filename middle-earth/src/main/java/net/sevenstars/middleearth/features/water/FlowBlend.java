package net.sevenstars.middleearth.features.water;

/**
 * The blend RiverFlow reads its cell vectors through: plain maths, kept apart so it can be tested without a game.
 */
public final class FlowBlend {
    private FlowBlend() {
    }

    /** a00 at (0, 0), a10 at (1, 0), a01 at (0, 1), a11 at (1, 1), read at (tx, tz) between them */
    public static float bilinear(float a00, float a10, float a01, float a11, float tx, float tz) {
        float top = a00 + (a10 - a00) * tx;
        float bottom = a01 + (a11 - a01) * tx;
        return top + (bottom - top) * tz;
    }
}

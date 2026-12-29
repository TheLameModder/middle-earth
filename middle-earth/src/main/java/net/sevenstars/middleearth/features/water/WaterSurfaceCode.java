package net.sevenstars.middleearth.features.water;

/**
 * The water surface payload carried in a water vertex's normal. Vanilla writes (0, 1, 0) on every water face, and its
 * terrain shader never reads the normal, so the three signed normal bytes are free to describe the water instead:
 *   x: flow x, z: flow z (blocks a tick, square-root companded up to MAX_FLOW, -63..63)
 *   y: v = depth code (4 bits) | sea (1) | frost (2), stored as v - 64 for v < 64 and v - 63 above, so never 0
 * Every byte stays within -64..64, so a payload's byte length is under 110, while any real unit normal, after
 * vanilla's truncation towards zero, is at least 127 - sqrt(3) long. terrain.vsh tells them apart by that length
 * (under MARKER) and a non-zero y; a degenerate quad's (0, 0, 0) normal is never taken for water.
 */
public final class WaterSurfaceCode {
    /** Flow speed the code saturates at: RiverFlow's strongest push. */
    public static final float MAX_FLOW = 3f;
    /** Depth the code saturates at, in blocks. */
    public static final float MAX_DEPTH = 16f;
    /** Byte length below which a normal is a payload (squared: 13924), with room on both sides. */
    public static final int MARKER = 118;
    public static final int FROST_LEVELS = 3;

    private static final int FLOW_STEPS = 63, DEPTH_STEPS = 15;

    private WaterSurfaceCode() {
    }

    /** The flow byte for one flow component, in blocks a tick. */
    public static int flowByte(float flow) {
        float a = Math.min(Math.abs(flow), MAX_FLOW) / MAX_FLOW;
        int b = Math.round(FLOW_STEPS * (float) Math.sqrt(a));
        return flow < 0 ? -b : b;
    }

    public static float flowOf(int b) {
        float a = Math.abs(b) / (float) FLOW_STEPS;
        return Math.copySign(a * a * MAX_FLOW, b);
    }

    /** 0..15, finest in the shallows. */
    public static int depthCode(float depth) {
        float a = Math.clamp(depth, 0f, MAX_DEPTH) / MAX_DEPTH;
        return Math.round(DEPTH_STEPS * (float) Math.sqrt(a));
    }

    public static float depthOf(int code) {
        float a = code / (float) DEPTH_STEPS;
        return a * a * MAX_DEPTH;
    }

    /** The y byte for a depth code, the sea bit and a frost level (0..3). */
    public static int yByte(int depthCode, boolean sea, int frost) {
        int v = (depthCode & 15) | (sea ? 16 : 0) | (Math.clamp(frost, 0, FROST_LEVELS) << 5);
        return v < 64 ? v - 64 : v - 63;
    }

    /** The 7-bit value back from a y byte. */
    public static int yValue(int b) {
        return b < 0 ? b + 64 : b + 63;
    }

    public static int depthCodeOf(int yValue) {
        return yValue & 15;
    }

    public static boolean seaOf(int yValue) {
        return (yValue & 16) != 0;
    }

    public static int frostOf(int yValue) {
        return yValue >> 5;
    }

    /** The float to hand VertexConsumer.normal so that vanilla stores exactly byte b (it truncates f * 127 towards zero). */
    public static float toNormal(int b) {
        return b == 0 ? 0f : (b + Math.copySign(0.5f, b)) / 127f;
    }

    /** Vanilla's normal byte for a float, as BufferBuilder writes it. */
    public static int vanillaByte(float f) {
        return (byte) ((int) (Math.clamp(f, -1f, 1f) * 127f) & 255);
    }

    /** Whether three stored normal bytes are a payload rather than a real normal (the test terrain.vsh makes). */
    public static boolean isPayload(int x, int y, int z) {
        return y != 0 && x * x + y * y + z * z < MARKER * MARKER;
    }
}

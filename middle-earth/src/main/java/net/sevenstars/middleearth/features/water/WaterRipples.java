package net.sevenstars.middleearth.features.water;

import java.util.Random;

/**
 * The ripple tile the water surface samples (me_water.glsl): a square RGBA8 image that repeats seamlessly, made from
 * our own sum of periodic waves on whole-number wave vectors, so every wave fits the tile exactly. Shorter waves get
 * steeply less height, which reads as small wind ripples rather than swell.
 *   R, G  the slope along x and along y, mapped from -1..1 (the steepest slope in the tile is exactly 1)
 *   B     the height, 0..1
 *   A     a second, unrelated height, 0..1, for whitewater and fall streaks
 * Pure and deterministic: the same size and seed always give the same bytes.
 */
public final class WaterRipples {
    public static final int WAVES = 12;
    public static final long SEED = 0x57A7E5L;
    // wave vectors in whole cycles across the tile
    private static final int MIN_CYCLES = 2, MAX_CYCLES = 10;
    // height falls with the wave number to this power
    private static final double FALLOFF = 1.5;
    private static final double TAU = Math.PI * 2;

    private WaterRipples() {
    }

    /** The tile, size × size texels, rows from y 0, four bytes a texel. */
    public static byte[] build(int size, long seed) {
        Random random = new Random(seed);
        double[][] main = waves(random), second = waves(random);
        int n = size * size;
        double[] sx = new double[n], sy = new double[n], h = new double[n], h2 = new double[n];
        double maxSlope = 1e-9;
        double[] out = new double[3];
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int i = x + y * size;
                double u = (double) x / size, v = (double) y / size;
                evaluate(main, u, v, out);
                sx[i] = out[0];
                sy[i] = out[1];
                h[i] = out[2];
                evaluate(second, u, v, out);
                h2[i] = out[2];
                maxSlope = Math.max(maxSlope, Math.sqrt(sx[i] * sx[i] + sy[i] * sy[i]));
            }
        }
        double[] hr = range(h), h2r = range(h2);
        byte[] rgba = new byte[n * 4];
        for (int i = 0; i < n; i++) {
            rgba[i * 4] = signedByte(sx[i] / maxSlope);
            rgba[i * 4 + 1] = signedByte(sy[i] / maxSlope);
            rgba[i * 4 + 2] = unitByte((h[i] - hr[0]) / (hr[1] - hr[0]));
            rgba[i * 4 + 3] = unitByte((h2[i] - h2r[0]) / (h2r[1] - h2r[0]));
        }
        return rgba;
    }

    // WAVES distinct wave vectors (cycles across the tile), each with a height and a phase
    private static double[][] waves(Random random) {
        double[][] w = new double[WAVES][];
        int made = 0;
        while (made < WAVES) {
            int kx = random.nextInt(2 * MAX_CYCLES + 1) - MAX_CYCLES, ky = random.nextInt(2 * MAX_CYCLES + 1) - MAX_CYCLES;
            double k = Math.sqrt(kx * kx + ky * ky);
            if (k < MIN_CYCLES || k > MAX_CYCLES || taken(w, made, kx, ky)) continue;
            w[made++] = new double[]{kx, ky, Math.pow(k, -FALLOFF), random.nextDouble() * TAU};
        }
        return w;
    }

    // a wave vector or its opposite already used (the two would make one standing wave)
    private static boolean taken(double[][] w, int made, int kx, int ky) {
        for (int i = 0; i < made; i++) {
            if ((w[i][0] == kx && w[i][1] == ky) || (w[i][0] == -kx && w[i][1] == -ky)) return true;
        }
        return false;
    }

    // slope (per tile) along u and v, and height, of the wave sum at (u, v) in tile units
    private static void evaluate(double[][] waves, double u, double v, double[] out) {
        double dx = 0, dy = 0, h = 0;
        for (double[] w : waves) {
            double arg = TAU * (w[0] * u + w[1] * v) + w[3];
            double c = Math.cos(arg) * w[2] * TAU;
            dx += c * w[0];
            dy += c * w[1];
            h += Math.sin(arg) * w[2];
        }
        out[0] = dx;
        out[1] = dy;
        out[2] = h;
    }

    private static double[] range(double[] a) {
        double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
        for (double d : a) {
            lo = Math.min(lo, d);
            hi = Math.max(hi, d);
        }
        return new double[]{lo, Math.max(hi, lo + 1e-9)};
    }

    /** -1..1 to the byte that reads back as it through value / 255 * 2 - 1. */
    public static byte signedByte(double s) {
        return unitByte(s * 0.5 + 0.5);
    }

    private static byte unitByte(double t) {
        return (byte) Math.round(Math.clamp(t, 0.0, 1.0) * 255.0);
    }
}

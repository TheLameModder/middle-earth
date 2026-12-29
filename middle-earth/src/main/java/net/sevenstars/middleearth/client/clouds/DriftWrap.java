package net.sevenstars.middleearth.client.clouds;

/**
 * The clouds' noise offsets from the sky's drift, wrapped so the shader's floats stay precise. The noise has no common
 * period, so a wrap would jump the field: in the PERIOD-wide fade before it the shader blends toward the offset it is
 * about to land on, and at the wrap itself the live offset already equals it.
 */
public final class DriftWrap {
    /** The offsets wrap here (twice this in the shader, under 2^19, where a float still holds a sixteenth of a block). */
    public static final double PERIOD = 262144;
    /** A wrap cross-fades over this many ticks (some 20 s). */
    public static final double FADE_TICKS = 400;
    /** The shader doubles the offsets it is given. */
    public static final double SHADER_FACTOR = 2;

    private DriftWrap() {
    }

    /** The wrapped offset the shader is given for a layer axis that has drifted by {@code drift} blocks. */
    public static double offset(double drift) {
        return -drift / SHADER_FACTOR % PERIOD;
    }

    /**
     * The wrapped offset as it will be once the fade's end is reached, {@code driftAhead} being the drift FADE_TICKS
     * later; the same as {@link #offset} when no wrap comes between.
     */
    public static double afterWrap(double drift, double driftAhead) {
        long k = (long) (-driftAhead / SHADER_FACTOR / PERIOD);
        return -drift / SHADER_FACTOR - k * PERIOD;
    }

    /** How far a wrap between now and the fade's end has come, 0 to 1; 0 when none comes. */
    public static double progress(double drift, double driftAhead) {
        double u = -drift / SHADER_FACTOR, v = -driftAhead / SHADER_FACTOR;
        long k0 = (long) (u / PERIOD), k1 = (long) (v / PERIOD);
        if (k0 == k1) return 0;
        double edge = (Math.abs(k1) > Math.abs(k0) ? k1 : k0) * PERIOD;
        return Math.max(0, Math.min(1, 1 - (edge - u) / (v - u)));
    }
}

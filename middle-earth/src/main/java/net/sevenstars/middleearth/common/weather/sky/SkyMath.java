package net.sevenstars.middleearth.common.weather.sky;

/**
 * The sky model's scale, its two clocks and its small closed-form pieces of meteorology. Everything here is pure and
 * uses StrictMath, so the server and every client get the same bits from the same inputs.
 * Scale: a block is 20 m across and 6.8 m tall. Clocks: the synoptic clock is the world clock, which runs 72 times
 * real time (a 20-minute day); the convective clock runs k_c times real time, so towers and storms keep a watchable
 * pace. Both are read from world ticks only.
 */
public final class SkyMath {
    public static final double METRES_ACROSS = 20, METRES_TALL = 6.8;
    public static final double WORLD_TIME_SCALE = 72;
    public static final double TICKS_PER_SECOND = 20;
    // metres of cloud base per kelvin of dew-point depression (Espy's rule)
    public static final double LCL_PER_KELVIN = 125;
    // Magnus fit over water, °C
    private static final double MAGNUS_A = 17.62, MAGNUS_B = 243.12;

    private SkyMath() {
    }

    /** real seconds elapsed on the convective clock by world tick `tick`, at k_c times real time */
    public static double convectiveSeconds(long tick, double timeScale) {
        return tick / TICKS_PER_SECOND * timeScale;
    }

    /** real seconds elapsed on the synoptic (world) clock */
    public static double synopticSeconds(long tick) {
        return tick / TICKS_PER_SECOND * WORLD_TIME_SCALE;
    }

    /** a wind of `blocksPerTick` read as real metres a second, when it moves clouds on a clock k_c times real time */
    public static double metresPerSecond(double blocksPerTick, double timeScale) {
        return blocksPerTick * TICKS_PER_SECOND * METRES_ACROSS / timeScale;
    }

    /** cloud base height above the parcel's ground, metres */
    public static double lclMetres(double t, double td) {
        return LCL_PER_KELVIN * Math.max(0, t - td);
    }

    /** relative humidity 0..1 from temperature and dew point (°C) */
    public static double relativeHumidity(double t, double td) {
        double gamma = MAGNUS_A * td / (MAGNUS_B + td) - MAGNUS_A * t / (MAGNUS_B + t);
        return Math.min(1, StrictMath.exp(gamma));
    }

    /**
     * (x, z) turned clockwise seen from above by `radians` (north is -z, east +x: north turns toward east). Writes
     * into out[0..1] and returns it.
     */
    public static double[] turnClockwise(double x, double z, double radians, double[] out) {
        double c = StrictMath.cos(radians), s = StrictMath.sin(radians);
        out[0] = x * c - z * s;
        out[1] = x * s + z * c;
        return out;
    }

    /**
     * The thermal wind's direction from a horizontal temperature gradient (°C a block, gx and gz): it blows with the
     * cold air on its left, so a warm south gives a westerly. Unit vector into out, or zeros for no gradient.
     */
    public static double[] thermalWind(double gx, double gz, double[] out) {
        double len = Math.hypot(gx, gz);
        if (len < 1e-12) {
            out[0] = 0;
            out[1] = 0;
            return out;
        }
        out[0] = gz / len;
        out[1] = -gx / len;
        return out;
    }
}

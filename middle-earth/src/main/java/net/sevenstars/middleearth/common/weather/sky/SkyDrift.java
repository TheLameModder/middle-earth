package net.sevenstars.middleearth.common.weather.sky;

import net.sevenstars.middleearth.common.weather.ShireCalendar;
import net.sevenstars.middleearth.common.weather.Wind;
import net.sevenstars.middleearth.common.weather.WindData;

/**
 * How far each cloud layer has drifted since tick 0, in blocks, as a closed form of world time alone: every client and
 * the server get the same sky whatever their history or position, and the rain SkyWeather places stays under the
 * clouds drawn. The drift follows the prevailing wind over the Shire (Wind's steering point) through the year, wandering
 * in heading and speed as much as the wind data's variability allows, at the three layers' heights as LayerWinds turns
 * and strengthens them; local systems and fronts steer the clouds' shapes, not where the field sits. Velocities are
 * before the wind-strength settings, like LayerWinds. The reference is worked out once per wind table; the rest is
 * StrictMath, so the client's and server's offsets agree to the bit.
 */
public final class SkyDrift {
    public static final int LOW_X = LayerWinds.LOW_X, LOW_Z = LayerWinds.LOW_Z, MID_X = LayerWinds.MID_X, MID_Z = LayerWinds.MID_Z,
            HIGH_X = LayerWinds.HIGH_X, HIGH_Z = LayerWinds.HIGH_Z, SIZE = LayerWinds.SIZE;
    private static final double TICKS_PER_DAY = 24000, DAYS_PER_YEAR = 365.2422;
    private static final double YEAR_OMEGA = 2 * StrictMath.PI / (TICKS_PER_DAY * DAYS_PER_YEAR);
    // the season's phase at tick 0: the calendar's first day, against coldest at mid-Afteryule
    private static final double YEAR_PHASE = 2 * StrictMath.PI * ((ShireCalendar.START_DAY - 1) - 15.5) / DAYS_PER_YEAR;
    // the low layer's share of the zones' wind, Wind.prevailing at a middling gust
    private static final double LOW_SHARE = 0.16;
    // the heading's wander across the drift, and the gusts' along it: periods in ticks and shares of the layer's speed
    private static final double[] ACROSS_PERIOD = {60_000, 163_000}, ACROSS_SHARE = {0.6, 0.4};
    private static final double ALONG_PERIOD = 97_000, ALONG_SHARE = 0.25;
    // each layer wanders a little out of step with the one below
    private static final double[] LAYER_PHASE = {0, 0.7, 1.4};

    /** the drift's lasting part per layer: mean and seasonal velocity, and the wander's size across and along */
    record Reference(double[] mean, double[] season, double[] across, double[] along) {
    }

    private record Cached(WindData.Table table, Reference reference) {
    }

    private static volatile Cached cached;

    private SkyDrift() {
    }

    /** each layer's offset at a world time (ticks, partial ticks allowed), {lowX, lowZ, midX, midZ, highX, highZ} */
    public static double[] offset(double tick, double[] out) {
        return offset(tick, reference(), out);
    }

    /** each layer's drift velocity at a world time, blocks a tick: the offset's derivative */
    public static double[] velocity(double tick, double[] out) {
        return velocity(tick, reference(), out);
    }

    static Reference reference() {
        WindData.Table table = WindData.table();
        Cached c = cached;
        if (c != null && c.table() == table) return c.reference();
        Reference r = build(Wind.prevailingMean(Wind.REF_X, Wind.REF_Z, 1), Wind.prevailingMean(Wind.REF_X, Wind.REF_Z, -1),
                LayerWinds.meanJet(Wind.REF_X, Wind.REF_Z));
        cached = new Cached(table, r);
        return r;
    }

    /** the reference from the zones' wind in midsummer and midwinter ({vx, vz, variability}, null for none) and the jet */
    static Reference build(double[] summer, double[] winter, double[] jet) {
        double[] s = summer != null ? summer : new double[]{1, 0, 0}, w = winter != null ? winter : s;
        double[] mean = new double[SIZE], season = new double[SIZE], across = new double[SIZE], along = new double[SIZE];
        layers((s[0] + w[0]) / 2, (s[1] + w[1]) / 2, jet, mean);
        layers((s[0] - w[0]) / 2, (s[1] - w[1]) / 2, null, season);
        double variability = (s[2] + w[2]) / 2;
        for (int l = 0; l < SIZE; l += 2) {
            double vx = mean[l], vz = mean[l + 1], len = StrictMath.hypot(vx, vz);
            if (len < 1e-12) continue;
            // across: the mean's left-hand normal, scaled by how far the heading may wander
            across[l] = -vz * variability;
            across[l + 1] = vx * variability;
            along[l] = vx * ALONG_SHARE;
            along[l + 1] = vz * ALONG_SHARE;
        }
        return new Reference(mean, season, across, along);
    }

    // one horizontal wind at the three heights, as LayerWinds turns and strengthens it; the jet joins the high layer
    private static void layers(double zx, double zz, double[] jet, double[] out) {
        double lx = zx * LOW_SHARE, lz = zz * LOW_SHARE;
        double[] t = SkyMath.turnClockwise(lx * LayerWinds.MID_GAIN, lz * LayerWinds.MID_GAIN, LayerWinds.EKMAN_TURN, new double[2]);
        out[LOW_X] = lx;
        out[LOW_Z] = lz;
        out[MID_X] = t[0];
        out[MID_Z] = t[1];
        out[HIGH_X] = t[0] * LayerWinds.HIGH_GAIN + (jet != null ? jet[0] : 0);
        out[HIGH_Z] = t[1] * LayerWinds.HIGH_GAIN + (jet != null ? jet[1] : 0);
    }

    static double[] offset(double tick, Reference r, double[] out) {
        // the season s(t) = -cos(wt + p) integrates to -(sin(wt + p) - sin p) / w
        double seasonal = -(StrictMath.sin(YEAR_OMEGA * tick + YEAR_PHASE) - StrictMath.sin(YEAR_PHASE)) / YEAR_OMEGA;
        for (int l = 0; l < SIZE; l += 2) {
            double phase = LAYER_PHASE[l / 2], across = 0;
            for (int k = 0; k < ACROSS_PERIOD.length; k++) across += ACROSS_SHARE[k] * sineIntegral(tick, ACROSS_PERIOD[k], phase * (k + 1));
            double along = sineIntegral(tick, ALONG_PERIOD, phase + 2.1);
            for (int c = 0; c < 2; c++) {
                int i = l + c;
                out[i] = r.mean()[i] * tick + r.season()[i] * seasonal + r.across()[i] * across + r.along()[i] * along;
            }
        }
        return out;
    }

    static double[] velocity(double tick, Reference r, double[] out) {
        double seasonal = -StrictMath.cos(YEAR_OMEGA * tick + YEAR_PHASE);
        for (int l = 0; l < SIZE; l += 2) {
            double phase = LAYER_PHASE[l / 2], across = 0;
            for (int k = 0; k < ACROSS_PERIOD.length; k++) across += ACROSS_SHARE[k] * sine(tick, ACROSS_PERIOD[k], phase * (k + 1));
            double along = sine(tick, ALONG_PERIOD, phase + 2.1);
            for (int c = 0; c < 2; c++) {
                int i = l + c;
                out[i] = r.mean()[i] + r.season()[i] * seasonal + r.across()[i] * across + r.along()[i] * along;
            }
        }
        return out;
    }

    private static double sine(double tick, double period, double phase) {
        return StrictMath.sin(2 * StrictMath.PI * tick / period + phase);
    }

    // the integral from 0 of sin(wt + p): (cos p - cos(wt + p)) / w
    private static double sineIntegral(double tick, double period, double phase) {
        double w = 2 * StrictMath.PI / period;
        return (StrictMath.cos(phase) - StrictMath.cos(w * tick + phase)) / w;
    }
}

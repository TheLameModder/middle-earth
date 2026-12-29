package net.sevenstars.middleearth.common.weather.sky;

import net.sevenstars.middleearth.common.weather.Climate;
import net.sevenstars.middleearth.common.weather.WeatherFronts;
import net.sevenstars.middleearth.common.weather.WeatherOverrides;
import net.sevenstars.middleearth.common.weather.Wind;
import net.sevenstars.middleearth.config.WeatherConfigME;

import java.util.concurrent.ConcurrentHashMap;

/**
 * The wind at three heights, in blocks a tick like Wind.at, a pure function of position and world time.
 *  low (0.5-2 km): the surface wind without gusts (Wind.steady), which already turns in toward lows and carries the
 *      breezes, valley winds and gaps;
 *  mid (3-6 km): the geostrophic wind, the same prevailing flow and systems but turning round them without crossing
 *      in, about twice the surface speed and veered from it (friction near the ground takes half the speed and backs
 *      the wind toward low pressure);
 *  high (8-12 km): the mid wind plus a jet along the thermal wind, from the temperature gradient of the latitude, the
 *      regions and the fronts.
 * Ahead of a warm front the wind veers with height, behind a cold front it backs. Sampled on Wind's 512-block grid
 * every in-game minute and blended in space and time, like Wind.at.
 */
public final class LayerWinds {
    public static final int LOW_X = 0, LOW_Z = 1, MID_X = 2, MID_Z = 3, HIGH_X = 4, HIGH_Z = 5, SIZE = 6;
    // the wind aloft against the systems' surface swirl and the prevailing flow
    static final double MID_GAIN = 2.0, HIGH_GAIN = 1.2;
    // how far the wind above the friction layer is veered from the ground's prevailing wind
    static final double EKMAN_TURN = StrictMath.toRadians(25);
    // round lows and highs, the same amounts Wind uses at the surface
    private static final double LOW_SWIRL = 0.11, HIGH_SWIRL = 0.06;
    // the jet: blocks a tick per °C a block of gradient, and its cap
    private static final double JET_PER_GRADIENT = 2300, JET_MAX = 0.6;
    private static final double GRADIENT_STEP = 4096;
    // the most a front turns the mid wind from the low wind (the high wind turns twice as far)
    private static final double FRONT_TURN = Math.toRadians(25);
    private static final int MAX_NODES = 8192;
    private static final ConcurrentHashMap<Long, float[]> NODES = new ConcurrentHashMap<>();
    private static final ThreadLocal<double[]> SCRATCH = ThreadLocal.withInitial(() -> new double[2]);

    private LayerWinds() {
    }

    /** drops the cached grid, after the wind data or the weather config changes */
    public static void clearCache() {
        NODES.clear();
    }

    /** the three layers at a point into out[0..5] (LOW_X .. HIGH_Z), blocks a tick; returns out */
    public static float[] at(double x, double z, long tick, float[] out) {
        long b0 = Math.floorDiv(tick, Wind.REFRESH);
        double ft = (tick - b0 * Wind.REFRESH) / (double) Wind.REFRESH;
        double fx = x / Wind.NODE, fz = z / Wind.NODE;
        int i = (int) Math.floor(fx), j = (int) Math.floor(fz);
        double ax = fx - i, az = fz - j;
        for (int k = 0; k < SIZE; k++) out[k] = 0;
        for (int c = 0; c < 8; c++) {
            int di = c & 1, dj = (c >> 1) & 1, db = (c >> 2) & 1;
            double w = (di == 1 ? ax : 1 - ax) * (dj == 1 ? az : 1 - az) * (db == 1 ? ft : 1 - ft);
            if (w <= 0) continue;
            float[] n = node(i + di, j + dj, b0 + db);
            for (int k = 0; k < SIZE; k++) out[k] += (float) (w * n[k]);
        }
        double scale = WeatherConfigME.WIND_STRENGTH * WeatherOverrides.current().windScale();
        for (int k = 0; k < SIZE; k++) out[k] *= (float) scale;
        return out;
    }

    /** the 0-6 km shear in blocks a tick: the wind halfway between the mid and high layers against the low */
    public static double shear(float[] layers) {
        double ux = 0.5 * (layers[MID_X] + layers[HIGH_X]) - layers[LOW_X];
        double uz = 0.5 * (layers[MID_Z] + layers[HIGH_Z]) - layers[LOW_Z];
        return Math.hypot(ux, uz);
    }

    private static float[] node(int i, int j, long bucket) {
        long key = (bucket << 22) | ((long) (i & 0x7FF) << 11) | (j & 0x7FF);
        float[] v = NODES.get(key);
        if (v != null) return v;
        v = compute(i * (double) Wind.NODE, j * (double) Wind.NODE, bucket * Wind.REFRESH);
        if (NODES.size() > MAX_NODES) NODES.keySet().removeIf(k -> (k >> 22) < bucket - 2 || (k >> 22) > bucket + 2);
        NODES.put(key, v);
        return v;
    }

    // the three layers at a grid point, before the wind-strength settings
    private static float[] compute(double x, double z, long tick) {
        float[] v = new float[SIZE];
        Climate.Wind low = Wind.steady(x, z, tick);
        double scale = WeatherConfigME.WIND_STRENGTH * WeatherOverrides.current().windScale();
        double unscale = scale > 1e-9 ? 1 / scale : 0;
        v[LOW_X] = (float) (low.x() * unscale);
        v[LOW_Z] = (float) (low.z() * unscale);

        double[] p = Wind.prevailing(x, z, tick);
        float calm = Wind.calm(x, z, tick);
        double mx = p[0] * p[2] * (1 - 0.5 * calm), mz = p[1] * p[2] * (1 - 0.5 * calm);
        for (Wind.Sys s : Wind.lowsNear(x, z, 0, tick)) {
            double[] w = Wind.swirl(x - s.x(tick), z - s.z(tick), s.radius(), s.strength(tick) * LOW_SWIRL, 0);
            mx += w[0];
            mz += w[1];
        }
        for (Wind.Sys s : Wind.highsNear(x, z, 0, tick)) {
            double[] w = Wind.swirl(x - s.x(tick), z - s.z(tick), s.radius(), -s.strength(tick) * HIGH_SWIRL, 0);
            mx += w[0];
            mz += w[1];
        }
        double[] t = SCRATCH.get();
        SkyMath.turnClockwise(mx * MID_GAIN, mz * MID_GAIN, EKMAN_TURN, t);
        mx = t[0];
        mz = t[1];

        double[] jet = jet(x, z, tick);
        double hx = mx * HIGH_GAIN + jet[0], hz = mz * HIGH_GAIN + jet[1];

        double turn = frontTurn(x, z, tick);
        SkyMath.turnClockwise(mx, mz, turn, t);
        v[MID_X] = (float) t[0];
        v[MID_Z] = (float) t[1];
        SkyMath.turnClockwise(hx, hz, 2 * turn, t);
        v[HIGH_X] = (float) t[0];
        v[HIGH_Z] = (float) t[1];
        return v;
    }

    // the jet along the thermal wind, from the sea-level temperature gradient (latitude, regions, fronts)
    static double[] jet(double x, double z, long tick) {
        double gx = (temperature(x + GRADIENT_STEP, z, tick) - temperature(x - GRADIENT_STEP, z, tick)) / (2 * GRADIENT_STEP);
        double gz = (temperature(x, z + GRADIENT_STEP, tick) - temperature(x, z - GRADIENT_STEP, tick)) / (2 * GRADIENT_STEP);
        double[] dir = SkyMath.thermalWind(gx, gz, new double[2]);
        double speed = Math.min(JET_MAX, JET_PER_GRADIENT * Math.hypot(gx, gz));
        dir[0] *= speed;
        dir[1] *= speed;
        return dir;
    }

    /** the jet from the climate's own temperature gradient alone, without fronts: the sky's lasting drift */
    static double[] meanJet(double x, double z) {
        double gx = (Climate.mean(x + GRADIENT_STEP, 0, z) - Climate.mean(x - GRADIENT_STEP, 0, z)) / (2 * GRADIENT_STEP);
        double gz = (Climate.mean(x, 0, z + GRADIENT_STEP) - Climate.mean(x, 0, z - GRADIENT_STEP)) / (2 * GRADIENT_STEP);
        double[] dir = SkyMath.thermalWind(gx, gz, new double[2]);
        double speed = Math.min(JET_MAX, JET_PER_GRADIENT * Math.hypot(gx, gz));
        dir[0] *= speed;
        dir[1] *= speed;
        return dir;
    }

    private static double temperature(double x, double z, long tick) {
        return Climate.mean(x, 0, z) + Climate.frontAnomaly(x, z, tick);
    }

    // radians the wind turns clockwise going up: veering ahead of warm fronts, backing behind cold fronts
    private static double frontTurn(double x, double z, long tick) {
        double turn = 0;
        for (WeatherFronts.Front f : WeatherFronts.near(x, z, 0, tick)) {
            if (f.storm()) continue;
            double in = f.strength() * (1 - smooth(0.8, 1.6, f.reach(x, z)));
            if (in <= 0.001) continue;
            double ahead = smooth(-0.15, 0.15, f.along(x, z) / f.radius());
            if (f.kind() == WeatherFronts.Kind.WARM) turn += FRONT_TURN * in * ahead;
            else if (f.kind() == WeatherFronts.Kind.COLD) turn -= FRONT_TURN * in * (1 - ahead);
        }
        return Math.max(-2 * FRONT_TURN, Math.min(2 * FRONT_TURN, turn));
    }

    private static double smooth(double a, double b, double v) {
        double t = Math.min(1, Math.max(0, (v - a) / (b - a)));
        return t * t * (3 - 2 * t);
    }
}

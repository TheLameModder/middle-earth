package net.sevenstars.middleearth.common.weather.sky;

import net.sevenstars.middleearth.common.weather.Climate;
import net.sevenstars.middleearth.common.weather.WeatherFronts;

import java.util.concurrent.ConcurrentHashMap;

/**
 * The air near the ground, a pure function of position and world time: temperature, dew point, the cloud base they
 * give (the lifting condensation level, flat across a region and rising through a sunny afternoon) and the humidity.
 * The dew point is the day's mean temperature less the place's dew-point depression (Climate.dewDepression), less
 * still where a front is raining; the temperature swings about it over the day, so bases are low and fog can form at
 * dawn and they rise as the ground heats. Sampled on the shared 128-block lattice every in-game hour and blended in
 * space and time.
 */
public final class AirMass {
    public static final int T = 0, TD = 1, LCL = 2, BASE_Y = 3, RH = 4, SURFACE_Y = 5, SIZE = 6;
    /** the lattice the sky model shares with the cloud map, blocks */
    public static final int LATTICE = 128;
    private static final long REFRESH = 1200;
    // how much of the dew-point depression falling rain takes away (the air under a raining front nears saturation)
    private static final double RAIN_MOISTENING = 0.7;
    private static final int MAX_NODES = 32768;
    private static final ConcurrentHashMap<Long, float[]> NODES = new ConcurrentHashMap<>();

    private AirMass() {
    }

    /** drops the cached lattice, after the climate data or the weather config changes */
    public static void clearCache() {
        NODES.clear();
    }

    /** T, TD (°C), LCL (metres above the surface), BASE_Y (block y), RH (0..1) and SURFACE_Y into out; returns out */
    public static float[] at(double x, double z, long tick, float[] out) {
        long b0 = Math.floorDiv(tick, REFRESH);
        double ft = (tick - b0 * REFRESH) / (double) REFRESH;
        double fx = x / LATTICE, fz = z / LATTICE;
        int i = (int) Math.floor(fx), j = (int) Math.floor(fz);
        double ax = fx - i, az = fz - j;
        double t = 0, td = 0, surface = 0;
        for (int c = 0; c < 8; c++) {
            int di = c & 1, dj = (c >> 1) & 1, db = (c >> 2) & 1;
            double w = (di == 1 ? ax : 1 - ax) * (dj == 1 ? az : 1 - az) * (db == 1 ? ft : 1 - ft);
            if (w <= 0) continue;
            float[] n = node(i + di, j + dj, b0 + db);
            t += w * n[0];
            td += w * n[1];
            surface += w * n[2];
        }
        td = Math.min(td, t);
        double lcl = SkyMath.lclMetres(t, td);
        out[T] = (float) t;
        out[TD] = (float) td;
        out[LCL] = (float) lcl;
        out[BASE_Y] = (float) (surface + lcl / SkyMath.METRES_TALL);
        out[RH] = (float) SkyMath.relativeHumidity(t, td);
        out[SURFACE_Y] = (float) surface;
        return out;
    }

    private static float[] node(int i, int j, long bucket) {
        long key = (bucket << 26) | ((long) (i & 0x1FFF) << 13) | (j & 0x1FFF);
        float[] v = NODES.get(key);
        if (v != null) return v;
        v = compute(i * (double) LATTICE, j * (double) LATTICE, bucket * REFRESH);
        if (NODES.size() > MAX_NODES) NODES.keySet().removeIf(k -> (k >> 26) < bucket - 2 || (k >> 26) > bucket + 2);
        NODES.put(key, v);
        return v;
    }

    // {temperature, dew point, surface y} at a lattice point
    private static float[] compute(double x, double z, long tick) {
        float surface = Climate.surfaceY(x, z);
        long timeOfDay = Climate.clockTimeOfDay() + (tick - Climate.clockTick());
        float t = Climate.air(x, surface, z, tick, timeOfDay);
        float dayMean = t - Climate.diurnal(x, surface, z, timeOfDay);
        double rain = WeatherFronts.at(x, z, tick).rain();
        double depression = Climate.dewDepression(x, z) * (1 - RAIN_MOISTENING * rain);
        return new float[]{t, (float) (dayMean - depression), surface};
    }
}

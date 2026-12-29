package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.test.TestContext;
import net.sevenstars.middleearth.common.weather.Climate;
import net.sevenstars.middleearth.common.weather.WeatherClock;
import net.sevenstars.middleearth.common.weather.WeatherFronts;
import net.sevenstars.middleearth.common.weather.sky.AirMass;
import net.sevenstars.middleearth.common.weather.sky.LayerWinds;
import net.sevenstars.middleearth.common.weather.sky.SkyMath;
import net.sevenstars.middleearth.config.WeatherConfigME;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The global weather turns the sky in about half a minute (faster from /weather), and each front keeps one id over
 * its life so the sky can ease fronts in and out. The sky model's layers: wind turns and strengthens with height, the
 * cloud base rises through a sunny day, and both read the same from a cleared cache.
 */
public class WeatherPaceTests {
    private static final Logger LOG = LoggerFactory.getLogger("WeatherPaceTests");
    // land sample points across the map, and the hours compared (timeOfDay 0 is 6:00)
    private static final int SAMPLE_POINTS = 40;
    private static final long DAWN = 23000, AFTERNOON = 8000, DAY = 24000;
    private static final double SAMPLE_X0 = 20000, SAMPLE_Z0 = 30000, SAMPLE_STEP_X = 3700, SAMPLE_STEP_Z = 2900;
    // places the gated dump follows over two game days: the Shire, Rohan's plains, Harad
    private static final double[][] DUMP_PLACES = {{60000, 58000}, {104000, 104000}, {120000, 160000}};
    private static final long DUMP_STEP = 200, DUMP_SPAN = 2 * DAY;

    // seconds for the cloud to go from 5% to 95% of a change
    private static double skyTurn(boolean thunder, boolean snow, boolean commanded, boolean clearing) {
        int build = WeatherClock.buildTicks(thunder, snow, commanded);
        float from = clearing ? 1 : 0, to = clearing ? 0 : 1;
        WeatherClock c = WeatherClock.settled(from, thunder ? from : 0).next(0, to, thunder ? to : 0, build);
        long a = -1, b = -1;
        for (long t = 0; t < build * 4L; t++) {
            float k = c.at(t).cloudK();
            if (a < 0 && k >= 0.05f) a = t;
            if (k >= 0.95f) { b = t; break; }
        }
        return (b - a) / 20.0;
    }

    @GameTest
    public void skyTurnsInAboutHalfAMinute(TestContext ctx) {
        double rain = skyTurn(false, false, false, false), storm = skyTurn(true, false, false, false),
                clear = skyTurn(false, false, false, true), cmd = skyTurn(false, false, true, false);
        LOG.info("Sky turn (5-95% cloud): rain {} s, storm {} s, clearing {} s, /weather rain {} s", rain, storm, clear, cmd);
        ctx.assertTrue(rain >= 15 && rain <= 40, "rain sky turn " + rain + " s");
        ctx.assertTrue(storm >= 15 && storm <= 40, "storm sky turn " + storm + " s");
        ctx.assertTrue(clear >= 15 && clear <= 45, "clearing sky turn " + clear + " s");
        ctx.assertTrue(cmd >= 5 && cmd < rain, "/weather sky turn " + cmd + " s");
        ctx.complete();
    }

    @GameTest
    public void frontsKeepTheirIds(TestContext ctx) {
        int checked = 0;
        for (int i = 0; i < 40; i++) {
            double x = 20000 + i * 9000, z = 30000 + (i % 7) * 11000;
            long t = 100000L + i * 7919L;
            List<WeatherFronts.Front> a = WeatherFronts.near(x, z, 16000, t), b = WeatherFronts.near(x, z, 16000, t + 200);
            Set<Long> ids = new HashSet<>();
            for (WeatherFronts.Front f : a) ctx.assertTrue(ids.add(f.id()), "two fronts share an id");
            for (WeatherFronts.Front f : b) if (ids.contains(f.id())) checked++;
        }
        LOG.info("Fronts still there 10 s later with the same id: {}", checked);
        ctx.assertTrue(checked > 0, "no front kept its id over 10 s");
        ctx.complete();
    }

    // the first tick at or after the clock's now whose time of day is `hour`
    private static long tickAt(long hour, int daysOn) {
        long now = Climate.clockTick(), tod = Climate.clockTimeOfDay();
        return now + Math.floorMod(hour - tod, DAY) + daysOn * DAY;
    }

    private static List<double[]> landPoints() {
        List<double[]> out = new ArrayList<>();
        for (int i = 0; i < SAMPLE_POINTS * 4 && out.size() < SAMPLE_POINTS; i++) {
            double x = SAMPLE_X0 + (i % 29) * SAMPLE_STEP_X, z = SAMPLE_Z0 + (i * 7 % 41) * SAMPLE_STEP_Z;
            if (Climate.surfaceY(x, z) > Climate.SEA_Y + 2) out.add(new double[]{x, z});
        }
        return out;
    }

    @GameTest
    public void cloudBaseRisesThroughTheDay(TestContext ctx) {
        List<double[]> points = landPoints();
        ctx.assertTrue(points.size() >= SAMPLE_POINTS / 2, "found land to sample: " + points.size());
        float[] dawn = new float[AirMass.SIZE], noon = new float[AirMass.SIZE];
        int risen = 0;
        double[] afternoon = new double[points.size()];
        for (int i = 0; i < points.size(); i++) {
            double[] p = points.get(i);
            AirMass.at(p[0], p[1], tickAt(DAWN, 1), dawn);
            AirMass.at(p[0], p[1], tickAt(AFTERNOON, 1), noon);
            if (noon[AirMass.LCL] > dawn[AirMass.LCL]) risen++;
            afternoon[i] = noon[AirMass.LCL];
        }
        Arrays.sort(afternoon);
        double median = afternoon[afternoon.length / 2];
        LOG.info("Cloud base (measured): higher by 14:00 than at 5:00 at {} of {} land points; median 14:00 base {} m", risen, points.size(), Math.round(median));
        ctx.assertTrue(risen >= points.size() * 9 / 10, "the base rises through the day at most places: " + risen + " of " + points.size());
        ctx.assertTrue(median >= 300 && median <= 3000, "a fair afternoon's base is 300-3000 m: " + median);
        ctx.complete();
    }

    @GameTest
    public void windTurnsAndStrengthensWithHeight(TestContext ctx) {
        float[] w = new float[LayerWinds.SIZE];
        double low = 0, mid = 0, high = 0, turn = 0;
        int n = 0;
        for (double[] p : landPoints()) {
            for (int d = 0; d < 4; d++) {
                LayerWinds.at(p[0], p[1], tickAt(AFTERNOON, d), w);
                double l = Math.hypot(w[LayerWinds.LOW_X], w[LayerWinds.LOW_Z]), m = Math.hypot(w[LayerWinds.MID_X], w[LayerWinds.MID_Z]);
                if (l < 1e-4 || m < 1e-4) continue;
                low += l;
                mid += m;
                high += Math.hypot(w[LayerWinds.HIGH_X], w[LayerWinds.HIGH_Z]);
                double cos = (w[LayerWinds.LOW_X] * w[LayerWinds.MID_X] + w[LayerWinds.LOW_Z] * w[LayerWinds.MID_Z]) / (l * m);
                turn += Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, cos))));
                n++;
            }
        }
        ctx.assertTrue(n > 0, "sampled some wind");
        double scale = WeatherConfigME.CONVECTIVE_TIME_SCALE;
        LOG.info("Layer winds (measured, {} samples): low {} m/s, mid {} m/s, high {} m/s; low to mid turns {} degrees on average", n,
                fmt(SkyMath.metresPerSecond(low / n, scale)), fmt(SkyMath.metresPerSecond(mid / n, scale)), fmt(SkyMath.metresPerSecond(high / n, scale)), fmt(turn / n));
        ctx.assertTrue(mid > low * 1.3 && high > mid, "the wind strengthens with height");
        ctx.assertTrue(turn / n >= 5 && turn / n <= 70, "the wind turns between the low and mid layers: " + turn / n);
        ctx.complete();
    }

    @GameTest
    public void skyLayersReadTheSameFromAClearedCache(TestContext ctx) {
        float[] a = new float[LayerWinds.SIZE], b = new float[LayerWinds.SIZE], c = new float[AirMass.SIZE], d = new float[AirMass.SIZE];
        long tick = tickAt(AFTERNOON, 2) + 317;
        for (double[] p : landPoints()) {
            LayerWinds.at(p[0], p[1], tick, a);
            AirMass.at(p[0], p[1], tick, c);
            LayerWinds.clearCache();
            AirMass.clearCache();
            LayerWinds.at(p[0], p[1], tick, b);
            AirMass.at(p[0], p[1], tick, d);
            ctx.assertTrue(Arrays.equals(a, b) && Arrays.equals(c, d), "the sky layers at " + (int) p[0] + ", " + (int) p[1] + " are a pure function");
        }
        ctx.complete();
    }

    // gated: the three winds and the air over two game days at a few places, for the step-1 preview plots
    @GameTest(maxTicks = 20)
    public void skyLayersDump(TestContext ctx) throws IOException {
        if (!Boolean.getBoolean("middleearth.skyProbe")) {
            ctx.complete();
            return;
        }
        float[] w = new float[LayerWinds.SIZE], air = new float[AirMass.SIZE];
        double scale = WeatherConfigME.CONVECTIVE_TIME_SCALE;
        List<String> rows = new ArrayList<>();
        rows.add("place,tick,time_of_day,low_e,low_s,mid_e,mid_s,high_e,high_s,t,td,lcl_m,base_y,rh,front_rain,front_cloud");
        long start = tickAt(0, 0);
        for (int place = 0; place < DUMP_PLACES.length; place++) {
            double x = DUMP_PLACES[place][0], z = DUMP_PLACES[place][1];
            for (long t = start; t < start + DUMP_SPAN; t += DUMP_STEP) {
                LayerWinds.at(x, z, t, w);
                AirMass.at(x, z, t, air);
                WeatherFronts.Local f = WeatherFronts.at(x, z, t);
                rows.add(String.format(Locale.ROOT, "%d,%d,%d,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%.0f,%.1f,%.3f,%.3f,%.3f", place, t, Math.floorMod(t - start, DAY),
                        SkyMath.metresPerSecond(w[LayerWinds.LOW_X], scale), SkyMath.metresPerSecond(w[LayerWinds.LOW_Z], scale),
                        SkyMath.metresPerSecond(w[LayerWinds.MID_X], scale), SkyMath.metresPerSecond(w[LayerWinds.MID_Z], scale),
                        SkyMath.metresPerSecond(w[LayerWinds.HIGH_X], scale), SkyMath.metresPerSecond(w[LayerWinds.HIGH_Z], scale),
                        air[AirMass.T], air[AirMass.TD], air[AirMass.LCL], air[AirMass.BASE_Y], air[AirMass.RH], f.rain(), f.cloud()));
            }
        }
        Files.write(Path.of("sky_layers.csv"), rows);
        LOG.info("Sky layers dump: {} rows to sky_layers.csv", rows.size() - 1);
        ctx.complete();
    }

    private static String fmt(double v) {
        return String.format(Locale.ROOT, "%.1f", v);
    }
}

package net.sevenstars.middleearth.common.weather.sky;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The sky's drift is a closed form of time: none at tick 0, its rate is the drift velocity, a stepped sum of that
 * velocity arrives where the closed form says, it runs on smoothly across hours and days, and the same time always
 * gives the same offset.
 */
class SkyDriftTest {
    private static final SkyDrift.Reference REF = SkyDrift.build(new double[]{0.9, 0.2, 0.3}, new double[]{0.6, -0.4, 0.5}, new double[]{0.05, 0.01});
    private static final double HOUR = 1000, DAY = 24000;

    @Test
    void noDriftAtTickZero() {
        assertArrayEquals(new double[SkyDrift.SIZE], SkyDrift.offset(0, REF, new double[SkyDrift.SIZE]), 1e-12);
    }

    @Test
    void offsetRateIsTheVelocity() {
        double[] a = new double[SkyDrift.SIZE], b = new double[SkyDrift.SIZE], v = new double[SkyDrift.SIZE];
        for (double t : new double[]{1, 5_000, 333_333, 8_765_432, 52_000_000}) {
            SkyDrift.offset(t - 0.5, REF, a);
            SkyDrift.offset(t + 0.5, REF, b);
            SkyDrift.velocity(t, REF, v);
            for (int i = 0; i < SkyDrift.SIZE; i++) assertEquals(v[i], b[i] - a[i], 1e-6, "rate of layer value " + i + " at " + t);
        }
    }

    @Test
    void steppingArrivesWhereTheClosedFormSays() {
        double[] v0 = new double[SkyDrift.SIZE], v1 = new double[SkyDrift.SIZE], sum = new double[SkyDrift.SIZE];
        double start = 3 * DAY, end = start + 10 * DAY, step = 50;
        SkyDrift.velocity(start, REF, v0);
        for (double t = start; t < end; t += step) {
            SkyDrift.velocity(t + step, REF, v1);
            for (int i = 0; i < SkyDrift.SIZE; i++) sum[i] += (v0[i] + v1[i]) / 2 * step;
            System.arraycopy(v1, 0, v0, 0, SkyDrift.SIZE);
        }
        double[] a = SkyDrift.offset(start, REF, new double[SkyDrift.SIZE]), b = SkyDrift.offset(end, REF, new double[SkyDrift.SIZE]);
        for (int i = 0; i < SkyDrift.SIZE; i++) assertEquals(b[i] - a[i], sum[i], 1e-3 * Math.max(1, Math.abs(sum[i])), "layer value " + i);
    }

    @Test
    void smoothAcrossHoursAndDays() {
        double[] a = new double[SkyDrift.SIZE], b = new double[SkyDrift.SIZE];
        for (double edge : new double[]{HOUR, 7 * HOUR, DAY, 100 * DAY}) {
            SkyDrift.offset(edge - 1e-3, REF, a);
            SkyDrift.offset(edge + 1e-3, REF, b);
            for (int i = 0; i < SkyDrift.SIZE; i++) assertTrue(Math.abs(b[i] - a[i]) < 1e-2, "jump at " + edge);
        }
    }

    @Test
    void sameTimeSameOffset() {
        double t = 12_345_678.25;
        assertArrayEquals(SkyDrift.offset(t, REF, new double[SkyDrift.SIZE]), SkyDrift.offset(t, REF, new double[SkyDrift.SIZE]), 0);
    }

    @Test
    void layersSpeedUpWithHeight() {
        double low = Math.hypot(REF.mean()[SkyDrift.LOW_X], REF.mean()[SkyDrift.LOW_Z]);
        double mid = Math.hypot(REF.mean()[SkyDrift.MID_X], REF.mean()[SkyDrift.MID_Z]);
        assertTrue(mid > low, "the mid layer outruns the low");
    }
}

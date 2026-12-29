package net.sevenstars.middleearth.client.clouds;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The clouds' drift wrap: the offset given to the shader runs on without a jump across a wrap, the fade's progress
 * rises steadily from 0 to 1 over the fade, and an axis with no wrap coming is left as it is.
 */
class DriftWrapTest {
    // drift per tick, in blocks: both ways, slow and fast, so each sign of wrap is crossed
    private static final double[] SPEEDS = {0.32, -0.32, 1.2, -1.2};
    private static final double EDGE = DriftWrap.PERIOD * DriftWrap.SHADER_FACTOR;

    private static double drift(double speed, double tick) {
        return speed * tick;
    }

    // the field the shader sees: the live offset blended toward the offset after the wrap by the fade's progress
    private static double seen(double speed, double tick) {
        double now = drift(speed, tick), ahead = drift(speed, tick + DriftWrap.FADE_TICKS);
        double w = DriftWrap.progress(now, ahead);
        return w > 0 ? DriftWrap.afterWrap(now, ahead) : DriftWrap.offset(now);
    }

    private static double wrapTick(double speed, int wraps) {
        return wraps * EDGE / Math.abs(speed);
    }

    @Test
    void offsetIsContinuousAcrossTheWrap() {
        for (double speed : SPEEDS) {
            for (int wraps = 1; wraps <= 3; wraps++) {
                double at = wrapTick(speed, wraps);
                double before = seen(speed, at - 0.01), after = seen(speed, at + 0.01);
                // 0.02 ticks of drift, half that in the shader's own units
                assertEquals(before, after, Math.abs(speed) * 0.02, "jump at wrap " + wraps + " for speed " + speed);
                assertEquals(DriftWrap.offset(drift(speed, at + 0.01)), after, 1e-6, "lands on the live offset");
            }
        }
    }

    @Test
    void progressRisesFromZeroToOneOverTheFade() {
        for (double speed : SPEEDS) {
            double at = wrapTick(speed, 1), start = at - DriftWrap.FADE_TICKS;
            assertEquals(0, DriftWrap.progress(drift(speed, start - 1), drift(speed, start - 1 + DriftWrap.FADE_TICKS)), 1e-12);
            double last = 0;
            for (double tick = start; tick < at; tick += 10) {
                double w = DriftWrap.progress(drift(speed, tick), drift(speed, tick + DriftWrap.FADE_TICKS));
                assertTrue(w >= last - 1e-9, "progress falls at tick " + tick + " for speed " + speed);
                assertTrue(w >= 0 && w <= 1, "progress out of range: " + w);
                last = w;
            }
            assertTrue(last > 0.97, "progress short of 1 at the wrap: " + last);
            assertEquals(0.5, DriftWrap.progress(drift(speed, at - DriftWrap.FADE_TICKS / 2), drift(speed, at + DriftWrap.FADE_TICKS / 2)), 1e-6);
        }
    }

    @Test
    void axisWithNoWrapComingIsUnchanged() {
        for (double speed : SPEEDS) {
            for (double tick : new double[]{0, 1_000, 123_456, wrapTick(speed, 1) + 5_000}) {
                double now = drift(speed, tick), ahead = drift(speed, tick + DriftWrap.FADE_TICKS);
                assertEquals(0, DriftWrap.progress(now, ahead), 1e-12, "fading with no wrap at " + tick);
                assertEquals(DriftWrap.offset(now), DriftWrap.afterWrap(now, ahead), 1e-9, "after-wrap moved at " + tick);
            }
        }
    }

    @Test
    void offsetStaysUnderThePeriod() {
        for (double speed : SPEEDS) {
            for (double tick = 0; tick < 5e7; tick += 777_777) {
                assertTrue(Math.abs(DriftWrap.offset(drift(speed, tick))) < DriftWrap.PERIOD, "offset past the period at " + tick);
            }
        }
    }
}

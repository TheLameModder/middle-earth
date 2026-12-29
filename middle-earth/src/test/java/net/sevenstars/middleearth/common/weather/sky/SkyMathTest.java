package net.sevenstars.middleearth.common.weather.sky;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The sky model's closed forms: the cloud base from the dew-point depression, humidity, turning a wind clockwise,
 * the thermal wind's side, and the two clocks.
 */
class SkyMathTest {
    private static final double EPS = 1e-9;

    @Test
    void cloudBaseIs125MetresAKelvin() {
        assertEquals(1250, SkyMath.lclMetres(20, 10), EPS);
        assertEquals(0, SkyMath.lclMetres(10, 10), EPS);
        assertEquals(0, SkyMath.lclMetres(9, 10), EPS, "a dew point above the air never gives a negative base");
    }

    @Test
    void humidityIsFullAtTheDewPointAndFallsWithTheSpread() {
        assertEquals(1, SkyMath.relativeHumidity(15, 15), 1e-12);
        double rh = SkyMath.relativeHumidity(25, 10);
        assertTrue(rh > 0.35 && rh < 0.42, "25 °C over a 10 °C dew point is about 39%: " + rh);
    }

    @Test
    void clockwiseTurnsNorthTowardEast() {
        double[] out = SkyMath.turnClockwise(0, -1, Math.PI / 2, new double[2]);
        assertEquals(1, out[0], EPS);
        assertEquals(0, out[1], EPS);
    }

    @Test
    void thermalWindKeepsTheColdOnItsLeft() {
        // warmer to the south (+z): a westerly, blowing toward +x
        double[] out = SkyMath.thermalWind(0, 1e-4, new double[2]);
        assertEquals(1, out[0], EPS);
        assertEquals(0, out[1], EPS);
        double[] none = SkyMath.thermalWind(0, 0, new double[2]);
        assertEquals(0, none[0], EPS);
        assertEquals(0, none[1], EPS);
    }

    @Test
    void clocksReadWorldTicksOnly() {
        // a game day (24000 ticks) is a real day on the world clock, a twelfth of one at k_c = 6
        assertEquals(86400, SkyMath.synopticSeconds(24000), EPS);
        assertEquals(7200, SkyMath.convectiveSeconds(24000, 6), EPS);
        // 3 blocks a second moves cloud at 10 m/s on the convective clock at k_c = 6
        assertEquals(10, SkyMath.metresPerSecond(0.15, 6), EPS);
    }
}

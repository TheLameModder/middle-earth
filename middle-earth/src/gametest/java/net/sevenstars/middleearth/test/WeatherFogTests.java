package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.test.TestContext;
import net.sevenstars.middleearth.common.weather.WeatherFog;

/**
 * The weather's fog at the camera: no dust leaves the fog as it was, thicker dust only ever closes the view, a full
 * storm stays within its approved range, and dust and blizzard never stack past the thicker of the two.
 */
public class WeatherFogTests {
    private static final float VANILLA_END = 192, VANILLA_START = 160;
    private static final float[] GUSTS = {0, 0.5f, 1};

    @GameTest
    public void noDustLeavesTheFogAlone(TestContext context) {
        float k = WeatherFog.dustWeight(0, 0);
        context.assertTrue(k == 0, "weight " + k + " with no dust");
        context.assertTrue(WeatherFog.end(VANILLA_END, k, WeatherFog.dustEnd(0, 0, 0.5f)) == VANILLA_END, "end moved with no dust");
        context.assertTrue(WeatherFog.start(VANILLA_START, k) == VANILLA_START, "start moved with no dust");
        context.complete();
    }

    @GameTest
    public void thickerDustOnlyClosesTheView(TestContext context) {
        for (float gust : GUSTS) {
            float lastSand = Float.MAX_VALUE, lastHaboob = Float.MAX_VALUE, lastFog = Float.MAX_VALUE;
            for (int i = 0; i <= 100; i++) {
                float s = i / 100f;
                float sand = WeatherFog.dustEnd(s, 0, gust), haboob = WeatherFog.dustEnd(0, s, gust);
                float fog = WeatherFog.end(VANILLA_END, WeatherFog.dustWeight(s, 0), sand);
                context.assertTrue(sand <= lastSand && haboob <= lastHaboob && fog <= lastFog, "view opened at strength " + s + ", gust " + gust);
                context.assertTrue(fog <= VANILLA_END, "past vanilla's end at " + s);
                lastSand = sand;
                lastHaboob = haboob;
                lastFog = fog;
            }
        }
        context.complete();
    }

    @GameTest
    public void fullStormsStayInRange(TestContext context) {
        for (float gust : GUSTS) {
            float sand = WeatherFog.dustEnd(1, 0, gust), haboob = WeatherFog.dustEnd(0, 1, gust);
            context.assertTrue(sand >= WeatherFog.SANDSTORM_END * 0.89f && sand <= WeatherFog.SANDSTORM_END * 1.11f, "sandstorm " + sand);
            context.assertTrue(haboob >= WeatherFog.DUST_FLOOR && haboob <= WeatherFog.HABOOB_END * 1.11f, "haboob " + haboob);
            context.assertTrue(WeatherFog.dustEnd(0.2f, 0, gust) <= WeatherFog.DUST_CLEAR * 1.11f, "light dust past 40");
        }
        context.complete();
    }

    @GameTest
    public void blizzardKeepsItsThreshold(TestContext context) {
        context.assertTrue(WeatherFog.blizzardWeight(0.005f) == 0, "a trace of snow moved the fog");
        context.assertTrue(WeatherFog.blizzardWeight(0.01f) == 0, "the threshold itself moved the fog");
        float b = 0.5f;
        context.assertTrue(WeatherFog.blizzardWeight(b) == b * b * (3 - 2 * b), "the blizzard's curve changed");
        context.complete();
    }

    @GameTest
    public void dustAndBlizzardNeverStack(TestContext context) {
        float[] strengths = {0.1f, 0.3f, 0.6f, 1};
        for (float d : strengths) {
            for (float b : strengths) {
                for (float gust : GUSTS) {
                    float kd = WeatherFog.dustWeight(d, 0), endD = WeatherFog.dustEnd(d, 0, gust);
                    float kb = WeatherFog.blizzardWeight(b), endB = WeatherFog.blizzardEnd(gust);
                    float dustOnly = WeatherFog.end(VANILLA_END, kd, endD), blizzardOnly = WeatherFog.end(VANILLA_END, kb, endB);
                    boolean dust = WeatherFog.dustLeads(VANILLA_END, kd, endD, kb, endB);
                    float k = dust ? kd : kb;
                    float end = WeatherFog.end(VANILLA_END, k, dust ? endD : endB);
                    float start = WeatherFog.start(VANILLA_START, k);
                    context.assertTrue(end == Math.min(dustOnly, blizzardOnly), "end " + end + " not the thicker of " + dustOnly + ", " + blizzardOnly);
                    context.assertTrue(start <= end, "start " + start + " past end " + end);
                }
            }
        }
        context.complete();
    }

    @GameTest
    public void dustTintKeepsTheBrightness(TestContext context) {
        int night = 0xFF101418, day = 0xFFB0C4DE;
        for (int colour : new int[]{night, day}) {
            for (boolean haboob : new boolean[]{false, true}) {
                int tinted = WeatherFog.dustColour(colour, haboob, 1);
                float before = lum(colour), after = lum(tinted);
                context.assertTrue(Math.abs(after - before) <= 0.08f, "brightness " + before + " -> " + after);
            }
        }
        context.assertTrue(WeatherFog.dustColour(day, true, 0) == day, "colour moved at weight 0");
        context.complete();
    }

    private static float lum(int c) {
        return (0.3f * ((c >> 16) & 255) + 0.59f * ((c >> 8) & 255) + 0.11f * (c & 255)) / 255f;
    }
}

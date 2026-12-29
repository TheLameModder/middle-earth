package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.test.TestContext;
import net.sevenstars.middleearth.common.weather.SkyFlashRule;

/**
 * The sky flash our lightning gives vanilla: ground strikes near by as always, in-cloud flashes only under a shader
 * pack, never with flashes hidden or soft lightning, and no faster than the strobe gap.
 */
public class IrisWeatherTests {
    private static final int CLOUD = 0, GROUND = SkyFlashRule.GROUND_KIND, DUST = 2, PLUME = 3;
    private static final double LONG_AGO = 1e9;

    @GameTest
    public void groundStrikesFlashAsBefore(TestContext context) {
        for (boolean pack : new boolean[]{false, true}) {
            context.assertTrue(SkyFlashRule.ticks(GROUND, sq(1000), pack, false, false, 0) == 2, "near strike, pack " + pack);
            context.assertTrue(SkyFlashRule.ticks(GROUND, sq(1600), pack, false, false, 0) == 0, "far strike, pack " + pack);
        }
        context.complete();
    }

    @GameTest
    public void cloudFlashesOnlyUnderAPack(TestContext context) {
        for (int kind : new int[]{CLOUD, DUST, PLUME}) {
            context.assertTrue(SkyFlashRule.ticks(kind, sq(500), false, false, false, LONG_AGO) == 0, "no pack, kind " + kind);
            context.assertTrue(SkyFlashRule.ticks(kind, sq(500), true, false, false, LONG_AGO) == 2, "near, kind " + kind);
            context.assertTrue(SkyFlashRule.ticks(kind, sq(2000), true, false, false, LONG_AGO) == 1, "mid, kind " + kind);
            context.assertTrue(SkyFlashRule.ticks(kind, sq(3000), true, false, false, LONG_AGO) == 0, "far, kind " + kind);
        }
        context.complete();
    }

    @GameTest
    public void hiddenFlashesAndSoftLightningNeverFlash(TestContext context) {
        for (int kind : new int[]{CLOUD, GROUND, DUST, PLUME}) {
            for (boolean pack : new boolean[]{false, true}) {
                context.assertTrue(SkyFlashRule.ticks(kind, sq(100), pack, true, false, LONG_AGO) == 0, "hidden, kind " + kind);
                context.assertTrue(SkyFlashRule.ticks(kind, sq(100), pack, false, true, LONG_AGO) == 0, "soft, kind " + kind);
            }
        }
        context.complete();
    }

    @GameTest
    public void cloudFlashesKeepTheirGap(TestContext context) {
        double gap = SkyFlashRule.CLOUD_FLASH_GAP;
        context.assertTrue(SkyFlashRule.ticks(CLOUD, sq(500), true, false, false, gap * 0.5) == 0, "inside the gap");
        context.assertTrue(SkyFlashRule.ticks(CLOUD, sq(500), true, false, false, gap) == 2, "at the gap");
        // the gap holds back only in-cloud flashes, never a strike
        context.assertTrue(SkyFlashRule.ticks(GROUND, sq(500), true, false, false, 0) == 2, "strike inside the gap");
        context.complete();
    }

    private static double sq(double d) {
        return d * d;
    }
}

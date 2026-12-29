package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.test.TestContext;
import net.sevenstars.middleearth.client.lod.LateDraw;

/**
 * The far view's fallback: it stops drawing after the opaque terrain only after MISSES_BEFORE_FALLBACK missed frames
 * in a row, a drawn frame starts the count again, and once it has fallen back it stays there.
 */
public class LateDrawTests {
    private static final int N = LateDraw.MISSES_BEFORE_FALLBACK;

    @GameTest
    public void stragglingMissesKeepTheLateDraw(TestContext context) {
        LateDraw late = new LateDraw();
        for (int round = 0; round < 50; round++) {
            for (int i = 0; i < N - 1; i++) context.assertTrue(late.frameStart(true), "fell back after " + (i + 1) + " misses in a row");
            late.drawn();
            context.assertTrue(late.frameStart(false), "fell back on a drawn frame");
        }
        context.assertTrue(late.frameStart(false), "frames with nothing to draw should never count");
        context.complete();
    }

    @GameTest
    public void missesInARowFallBackForGood(TestContext context) {
        LateDraw late = new LateDraw();
        for (int i = 0; i < N - 1; i++) late.frameStart(true);
        context.assertFalse(late.frameStart(true), "still late after " + N + " misses in a row");
        late.drawn();
        context.assertFalse(late.frameStart(false), "the fallback should hold once taken");
        context.assertFalse(late.late(), "the fallback should hold once taken");
        context.complete();
    }

    @GameTest
    public void framesWithoutADrawDoNotBreakTheRun(TestContext context) {
        // a frame with nothing to draw is neither a miss nor a draw: misses either side of it still add up
        LateDraw late = new LateDraw();
        for (int i = 0; i < N - 1; i++) {
            context.assertTrue(late.frameStart(true), "fell back too early");
            context.assertTrue(late.frameStart(false), "fell back on a frame with nothing to draw");
        }
        context.assertFalse(late.frameStart(true), "misses around frames with nothing to draw should still add up");
        context.complete();
    }
}

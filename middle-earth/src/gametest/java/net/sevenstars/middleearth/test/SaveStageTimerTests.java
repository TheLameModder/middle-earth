package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.test.TestContext;
import net.sevenstars.middleearth.perf.SaveStageTimers;

/** The save-stage timers cost nothing and log nothing unless asked for; when on they count what they time, and the p95 reads the right bucket. */
public class SaveStageTimerTests {
    @GameTest
    public void timersLogOnlyWhenOn(TestContext context) {
        if (!SaveStageTimers.ENABLED) {
            context.assertTrue(SaveStageTimers.start() == 0L, "an off timer read the clock");
            SaveStageTimers.end(SaveStageTimers.Stage.COPY, 0L);
            context.assertTrue(SaveStageTimers.describeAndReset().isEmpty(), "off timers wrote to the stats line");
        } else {
            SaveStageTimers.describeAndReset();
            SaveStageTimers.end(SaveStageTimers.Stage.FORCE, SaveStageTimers.start());
            String line = SaveStageTimers.describeAndReset();
            context.assertTrue(line.contains("force 1 ("), "a timed force was not counted: " + line);
        }
        context.complete();
    }

    @GameTest
    public void p95ComesFromTheRightBucket(TestContext context) {
        context.assertTrue(SaveStageTimers.bucket(0) == 0 && SaveStageTimers.bucket(8_191) == 0, "under 8 us is not the first bucket");
        context.assertTrue(SaveStageTimers.bucket(8_192) == 1 && SaveStageTimers.bucket(16_383) == 1, "8 to 16 us is not the second bucket");
        context.assertTrue(SaveStageTimers.bucket(Long.MAX_VALUE) == 23, "the longest times are not in the last bucket");
        long[] counts = new long[24];
        counts[3] = 94; // under 64 us
        counts[10] = 6; // under 8.39 ms
        String p95 = SaveStageTimers.p95(counts);
        context.assertTrue(p95.equals("under 8.39 ms"), "p95 of 94 fast and 6 slow read " + p95);
        counts[10] = 5;
        counts[3] = 95;
        context.assertTrue(SaveStageTimers.p95(counts).equals("under 0.07 ms"), "p95 at exactly 95% fast read " + SaveStageTimers.p95(counts));
        context.complete();
    }
}

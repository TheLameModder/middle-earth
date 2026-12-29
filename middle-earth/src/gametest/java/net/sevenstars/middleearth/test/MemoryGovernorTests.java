package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.test.TestContext;
import net.sevenstars.middleearth.perf.memory.MemoryGovernor.Policy;
import net.sevenstars.middleearth.perf.memory.PlayIdle;
import net.sevenstars.middleearth.perf.memory.PlayIdle.Screen;

/**
 * The memory governor's decisions apart from the JVM: calm only after ten quiet seconds, load ending calm at once,
 * who counts as playing, and the headroom floor (live heap plus max(512 MB, 25%), within the ceiling) that the G1
 * free ratio must keep.
 */
public class MemoryGovernorTests {
    private static final long MB = 1L << 20, GB = 1L << 30;

    @GameTest
    public void calmWaitsAndLoadEndsIt(TestContext context) {
        Policy policy = new Policy();
        for (int s = 1; s < 10; s++) context.assertFalse(policy.step(false), "calm after only " + s + " quiet seconds");
        context.assertTrue(policy.step(false), "not calm after ten quiet seconds");
        context.assertFalse(policy.step(true), "still calm under load");
        for (int s = 1; s < 10; s++) context.assertFalse(policy.step(false), "calm again after only " + s + " quiet seconds");
        context.assertTrue(policy.step(false), "not calm again after ten quiet seconds");
        policy.reset();
        context.assertFalse(policy.calm(), "still calm after a reset");
        context.complete();
    }

    @GameTest
    public void activePlayKeepsItOutOfCalm(TestContext context) {
        Policy policy = new Policy();
        for (int i = 0; i < 30; i++) context.assertFalse(policy.step(false, true), "calm while someone was playing");
        for (int i = 0; i < 9; i++) context.assertFalse(policy.step(false, false), "calm came before ten quiet seconds");
        context.assertTrue(policy.step(false, false), "ten quiet seconds without play should be calm");
        context.assertFalse(policy.step(false, true), "play should end calm at once");
        Policy server = new Policy();
        for (int i = 0; i < 9; i++) server.step(false);
        context.assertTrue(server.step(false), "the server rule should be unchanged: ten quiet seconds is calm");
        context.complete();
    }

    @GameTest
    public void standingStillForTenMinutesIsStillPlay(TestContext context) {
        Policy policy = new Policy();
        for (int s = 0; s < 600; s++) context.assertFalse(policy.step(false, true), "calm after " + s + " s of play with no load");
        context.complete();
    }

    @GameTest
    public void clientIdleOnlyWhenNobodyCanSeeIt(TestContext context) {
        long brief = 5_000_000_000L, halfMinute = PlayIdle.UNFOCUSED_IDLE_NS;
        context.assertTrue(PlayIdle.clientPlaying(true, false, Screen.NONE, true, 0, 1), "in the world, focused, should be play");
        context.assertTrue(PlayIdle.clientPlaying(true, false, Screen.CHAT, true, 0, 1), "chat open should be play");
        context.assertFalse(PlayIdle.clientPlaying(true, false, Screen.OTHER, true, 0, 1), "a menu held open should be idle");
        context.assertFalse(PlayIdle.clientPlaying(true, true, Screen.OTHER, true, 0, 1), "paused should be idle");
        context.assertFalse(PlayIdle.clientPlaying(false, false, Screen.NONE, true, 0, 0), "out of a world should be idle");
        context.assertTrue(PlayIdle.clientPlaying(true, false, Screen.NONE, false, brief, 1), "a few seconds unfocused should be play");
        context.assertFalse(PlayIdle.clientPlaying(true, false, Screen.NONE, false, halfMinute, 1), "half a minute unfocused should be idle");
        context.assertFalse(PlayIdle.clientPlaying(true, false, Screen.NONE, false, halfMinute, 0), "on a remote server, half a minute unfocused should be idle");
        context.complete();
    }

    @GameTest
    public void othersConnectedKeepTheGameInPlay(TestContext context) {
        long halfMinute = PlayIdle.UNFOCUSED_IDLE_NS;
        context.assertTrue(PlayIdle.clientPlaying(true, false, Screen.OTHER, true, 0, 2), "a menu with LAN players on should be play");
        context.assertTrue(PlayIdle.clientPlaying(true, false, Screen.NONE, false, halfMinute, 2), "unfocused with LAN players on should be play");
        context.assertFalse(PlayIdle.clientPlaying(true, true, Screen.OTHER, true, 0, 1), "the host alone, paused, should be idle");
        context.assertFalse(PlayIdle.dedicatedPlaying(0), "an empty dedicated server should be idle");
        context.assertTrue(PlayIdle.dedicatedPlaying(1), "a dedicated server with a player on should be play");
        context.complete();
    }

    @GameTest
    public void floorKeepsTheMargin(TestContext context) {
        long ceiling = 6 * GB;
        context.assertTrue(Policy.floor(1 * GB, ceiling) == 1 * GB + 512 * MB, "a small heap keeps 512 MB spare");
        context.assertTrue(Policy.floor(4 * GB, ceiling) == 5 * GB, "a large heap keeps a quarter spare");
        context.assertTrue(Policy.floor(5 * GB + 512 * MB, ceiling) == ceiling, "the floor went past the ceiling");
        context.complete();
    }

    @GameTest
    public void freeRatioNeverShrinksBelowTheFloor(TestContext context) {
        long ceiling = 8 * GB;
        for (long live = 64 * MB; live <= ceiling; live += 64 * MB) {
            int max = Policy.maxFreeRatio(live, ceiling);
            int min = Policy.minFreeRatio(max);
            context.assertTrue(max >= 10 && max <= 70, "ratio " + max + " out of range at " + live / MB + " MB live");
            context.assertTrue(min <= max && min <= 40, "min ratio " + min + " above max " + max);
            // G1 shrinks to no less than live / (1 - max / 100); that must still cover the floor (or the 70% cap)
            long kept = (long) (live / (1 - max / 100.0));
            long floor = Policy.floor(live, ceiling);
            context.assertTrue(max == 70 || kept >= floor - MB, "at " + live / MB + " MB live G1 could shrink to "
                    + kept / MB + " MB, under the floor of " + floor / MB + " MB");
        }
        context.assertTrue(Policy.maxFreeRatio(0, ceiling) == 70, "no reading should keep the default");
        context.complete();
    }
}

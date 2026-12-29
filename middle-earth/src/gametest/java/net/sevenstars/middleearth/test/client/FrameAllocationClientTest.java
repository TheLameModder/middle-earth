package net.sevenstars.middleearth.test.client;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.sevenstars.middleearth.client.MapPreparationScreen;
import net.sevenstars.middleearth.client.render.FrameStats;
import net.sevenstars.middleearth.features.generation.dimension.DimensionRegistryME;
import net.sevenstars.middleearth.features.generation.map.MapPreparation;
import net.sevenstars.middleearth.perf.GcWatch;
import net.sevenstars.middleearth.perf.memory.MemoryGovernor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;
import java.util.Locale;

/**
 * Our draw passes (batched terrain and the far view) must not allocate once a still view has settled: with the camera
 * held over loaded land and the far view built, the bytes the render thread allocates inside those passes stay under
 * BUDGET on nearly every frame. Garbage made every frame is what fills the young generation and brings the collector's
 * pauses, so this guards the frame-time hitches. The whole render thread's figure is logged beside it for the record.
 * No periodic background collection may run meanwhile: a player in the world is playing, however still.
 */
public class FrameAllocationClientTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("middle-earth-frame-allocation-test");
    private static final String DIM = DimensionRegistryME.ME_DIMENSION_ID.toString();
    // low river land (the light-brick test's spot), with far land in every direction
    private static final int X = 108100, Z = 40400, EYE_ABOVE = 40, ARRIVE_Y = 300;
    private static final long BUDGET = 2048;
    // the share of sampled frames allowed over budget (a cache refill or a late tile on a rare frame)
    private static final double OVER_SHARE = 0.05;
    private static final int LOAD_TICKS = 20 * 120, SETTLE_TICKS = 20 * 45, SAMPLES = 400;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        ctx.waitFor(client -> MapPreparation.isReady(), 20 * 60 * 30);
        if (MapPreparation.failure() != null) throw new AssertionError("map preparation failed", MapPreparation.failure());
        ctx.waitFor(client -> client.currentScreen != null && !(client.currentScreen instanceof MapPreparationScreen), 20 * 60);
        ctx.waitTicks(40);
        if (ctx.computeOnClient(client -> client.currentScreen.getClass().getSimpleName().equals("HardwarePopupScreen")))
            ctx.clickScreenButton("gui.yes");
        if (ctx.computeOnClient(client -> FrameStats.allocatedLastFrame()) < 0)
            throw new AssertionError("this JVM can't count thread allocation; the test would prove nothing");
        try (TestSingleplayerContext sp = ctx.worldBuilder().adjustSettings(creator -> creator.setCheatsEnabled(true)).create()) {
            ctx.runOnClient(client -> client.options.hudHidden = true);
            command(sp, "gamemode spectator @a");
            command(sp, "time set noon");
            command(sp, "weather clear");
            command(sp, String.format(Locale.ROOT, "execute in %s run tp @a %d %d %d 0 10", DIM, X, ARRIVE_Y, Z));
            ctx.waitFor(client -> client.world != null && client.currentScreen == null
                    && client.world.getRegistryKey().equals(DimensionRegistryME.ME_WORLD_KEY), LOAD_TICKS);
            command(sp, String.format(Locale.ROOT, "execute in %s positioned %d 0 %d positioned over motion_blocking run tp @a ~ ~%d ~ 0 10",
                    DIM, X, Z, EYE_ABOVE));
            sp.getClientWorld().waitForChunksRender(LOAD_TICKS);
            boolean fixed = holdMemoryIfUnfocused(ctx);
            long periodicBefore = GcWatch.periodicCollections();
            try {
                ctx.waitTicks(SETTLE_TICKS);
                sample(ctx);
            } finally {
                if (fixed) MemoryGovernor.adaptive = true;
            }
            long periodic = GcWatch.periodicCollections() - periodicBefore;
            if (periodic > 0)
                throw new AssertionError(periodic + " periodic background collections ran while the player was in the world");
        }
    }

    // an unfocused test window counts as idle after half a minute, which would let the background collection in
    private static boolean holdMemoryIfUnfocused(ClientGameTestContext ctx) {
        if (ctx.computeOnClient(client -> client.isWindowFocused()) || !MemoryGovernor.adaptive) return false;
        LOG.info("The test window has no focus: memory is held fixed for the run, so the periodic check covers less");
        MemoryGovernor.adaptive = false;
        return true;
    }

    private static void sample(ClientGameTestContext ctx) {
        long[] own = new long[SAMPLES], all = new long[SAMPLES];
        for (int i = 0; i < SAMPLES; i++) {
            ctx.waitTick();
            own[i] = ctx.computeOnClient(client -> FrameStats.ownAllocatedLastFrame());
            all[i] = ctx.computeOnClient(client -> FrameStats.allocatedLastFrame());
        }
        int over = 0;
        for (long b : own) if (b > BUDGET) over++;
        Arrays.sort(own);
        Arrays.sort(all);
        LOG.info("Our draw passes: median {} B, 95th {} B, max {} B, {} of {} frames over {} B; whole render thread: median {} B, 95th {} B",
                own[SAMPLES / 2], own[SAMPLES * 95 / 100], own[SAMPLES - 1], over, SAMPLES, BUDGET, all[SAMPLES / 2], all[SAMPLES * 95 / 100]);
        if (over > SAMPLES * OVER_SHARE)
            throw new AssertionError(String.format(Locale.ROOT, "our draw passes allocated over %d B on %d of %d settled frames (median %d B)",
                    BUDGET, over, SAMPLES, own[SAMPLES / 2]));
    }

    private static void command(TestSingleplayerContext sp, String command) {
        LOG.info("/{}", command);
        sp.getServer().runCommand(command);
    }
}

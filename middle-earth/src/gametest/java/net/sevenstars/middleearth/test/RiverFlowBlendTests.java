package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.sevenstars.middleearth.features.generation.chunkgen.map.GeneratedWater;
import net.sevenstars.middleearth.features.generation.chunkgen.map.MiddleEarthHeightMap;
import net.sevenstars.middleearth.features.generation.dimension.DimensionRegistryME;
import net.sevenstars.middleearth.features.generation.map.MiddleEarthMapRuntime;
import net.sevenstars.middleearth.features.water.RiverFlow;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.locks.LockSupport;

/**
 * The river and shore flow as swimmers, boats and the water texture feel it: it still runs downstream mid-river, it has
 * no step between neighbouring columns beyond what a bilinear read across one cell allows, and the coast has no
 * column left out of the sea inside it. Reads the painted map and the river field only.
 */
public class RiverFlowBlendTests {
    private static final Logger LOG = LoggerFactory.getLogger("RiverFlowBlendTests");
    private static final int CELL = 4, CENTRE = 2;
    // across one cell the read moves a quarter of the cell-to-cell difference, which is at most twice the larger push
    private static final float STEP_BOUND = 0.55f;
    private static final float EPS = 1e-4f;
    private static final int DOWNSTREAM_LOOK = 6;   // blocks along the flow where the water level is compared
    private static final float DOWNSTREAM_SHARE = 0.8f;
    private static final int POLL = 20, WAIT = 2400;
    private static final long PAUSE_MS = 500;
    // the Anduin vale window RiverSourceTests sweeps, and the southern coasts searched for a shore
    private static final int X0 = 60011, X1 = 120000, Z0 = 48007, Z1 = 96000;
    private static final int COAST_Z0 = 110000, COAST_Z1 = 160000, COAST_STEP = 499, COAST_WINDOW = 96;

    @GameTest(maxTicks = WAIT + 200)
    public void flowBlendsAndRunsDownstream(TestContext ctx) {
        ServerWorld me = ctx.getWorld().getServer().getWorld(DimensionRegistryME.ME_WORLD_KEY);
        if (me != null) me.getChunk(0, 0);
        else MiddleEarthHeightMap.setSeed(0L);
        await(ctx, 0);
    }

    // the river field is traced off-thread at first use; check again until it is. An idle test server runs WAIT ticks in
    // about two seconds, so each look that finds it unfinished gives the tracing PAUSE_MS of real time
    private void await(TestContext ctx, int waited) {
        if (RiverFlow.ready()) {
            check(ctx);
            return;
        }
        ctx.assertTrue(waited < WAIT, "the river field was not traced within " + WAIT + " ticks");
        LockSupport.parkNanos(PAUSE_MS * 1_000_000L);
        ctx.waitAndRun(POLL, () -> await(ctx, waited + POLL));
    }

    private void check(TestContext ctx) {
        downstream(ctx);
        steps(ctx);
        coast(ctx);
        TerrainDumpTests.dropRegions(MiddleEarthMapRuntime.getInstance());
        ctx.complete();
    }

    private void downstream(TestContext ctx) {
        int checked = 0, down = 0;
        float[] v = new float[2];
        for (int x = X0; x < X1 && checked < 2000; x += 61)
            for (int z = Z0; z < Z1 && checked < 2000; z += 61) {
                if (!RiverFlow.isRiver(MiddleEarthHeightMap.getBiomeFromMap(x, z).getBiomeKey()) || !RiverFlow.flow(x, z, v)) continue;
                float len = (float) Math.hypot(v[0], v[1]);
                int nx = x + Math.round(v[0] / len * DOWNSTREAM_LOOK), nz = z + Math.round(v[1] / len * DOWNSTREAM_LOOK);
                int here = GeneratedWater.level(x, z), next = GeneratedWater.level(nx, nz);
                if (here == Integer.MIN_VALUE || next == Integer.MIN_VALUE) continue;
                checked++;
                if (next <= here) down++;
            }
        LOG.info("Downstream: {} of {} river columns have water no higher {} blocks along their flow", down, checked, DOWNSTREAM_LOOK);
        ctx.assertTrue(checked > 50, "too few flowing river columns found: " + checked);
        ctx.assertTrue(down >= checked * DOWNSTREAM_SHARE, "only " + down + " of " + checked + " river columns flow downhill");
    }

    private void steps(TestContext ctx) {
        int pairs = 0, borders = 0, gained = 0;
        float worst = 0;
        float[] a = new float[2], b = new float[2];
        for (int line = 0; line < 8; line++) {
            int z = Z0 + line * 5987;
            for (int x = X0; x < X0 + 24000; x++) {
                boolean fa = RiverFlow.flow(x, z, a), fb = RiverFlow.flow(x + 1, z, b);
                if (!fa && !fb) continue;
                if (!fa) a[0] = a[1] = 0;
                if (!fb) b[0] = b[1] = 0;
                float big = largestCell(x, z);
                float step = (float) Math.hypot(b[0] - a[0], b[1] - a[1]);
                pairs++;
                if (fa != fb) borders++;
                // a column whose own cell lies still but now feels its neighbour's push through the ramp
                if (fa && RiverFlow.at((x >> 2 << 2) + CENTRE, (z >> 2 << 2) + CENTRE) == null) gained++;
                worst = Math.max(worst, big == 0 ? 0 : step / big);
                ctx.assertTrue(step <= STEP_BOUND * big + EPS, "a step of " + step + " at " + x + ", " + z + " (largest push " + big + ")");
            }
            TerrainDumpTests.dropRegions(MiddleEarthMapRuntime.getInstance());
        }
        LOG.info("Steps: {} neighbouring pairs, {} still-to-moving, {} columns in still cells gaining a push, worst step {} of the largest push",
                pairs, borders, gained, worst);
        ctx.assertTrue(pairs > 1000, "too few moving columns crossed: " + pairs);
    }

    // the largest push among the cells a pair of neighbouring columns reads between
    private static float largestCell(int x, int z) {
        int cx = Math.floorDiv(x - CENTRE, CELL), cz = Math.floorDiv(z - CENTRE, CELL);
        float big = 0;
        for (int i = 0; i <= 1; i++)
            for (int j = 0; j <= 1; j++) {
                float[] c = RiverFlow.at((cx + i) * CELL + CENTRE, (cz + j) * CELL + CENTRE);
                if (c != null) big = Math.max(big, (float) Math.hypot(c[0], c[1]));
            }
        return big;
    }

    private void coast(TestContext ctx) {
        int[] at = findCoast();
        ctx.assertTrue(at != null, "no coast found to check");
        int sea = 0, holes = 0;
        for (int x = at[0] - COAST_WINDOW / 2; x < at[0] + COAST_WINDOW / 2; x++)
            for (int z = at[1] - COAST_WINDOW / 2; z < at[1] + COAST_WINDOW / 2; z++) {
                if (RiverFlow.seaWater(x, z)) {
                    sea++;
                    continue;
                }
                if (RiverFlow.seaWater(x + 1, z) && RiverFlow.seaWater(x - 1, z) && RiverFlow.seaWater(x, z + 1) && RiverFlow.seaWater(x, z - 1)) holes++;
            }
        LOG.info("Coast at {}, {}: {} sea columns, {} columns left out inside the sea", at[0], at[1], sea, holes);
        ctx.assertTrue(holes == 0, holes + " columns inside the sea near " + at[0] + ", " + at[1] + " are not sea");
    }

    private static int[] findCoast() {
        for (int z = COAST_Z0; z < COAST_Z1; z += COAST_STEP) {
            for (int x = X0; x < X1; x += COAST_STEP) {
                int d = RiverFlow.shoreDistance(x, z);
                if (d >= 2 && RiverFlow.seaWater(x, z)) return new int[]{x, z};
            }
            TerrainDumpTests.dropRegions(MiddleEarthMapRuntime.getInstance());
        }
        return null;
    }
}

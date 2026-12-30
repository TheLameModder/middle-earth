package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.sevenstars.middleearth.features.generation.chunkgen.MiddleEarthChunkGenerator;
import net.sevenstars.middleearth.features.generation.chunkgen.map.GeneratedWater;
import net.sevenstars.middleearth.features.generation.chunkgen.map.LoreStreams;
import net.sevenstars.middleearth.features.generation.chunkgen.map.MiddleEarthHeightMap;
import net.sevenstars.middleearth.features.generation.dimension.DimensionRegistryME;
import net.sevenstars.middleearth.features.water.RiverFlow;
import net.sevenstars.middleearth.features.water.ice.RiverIce;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;
import java.util.Locale;
import java.util.TreeMap;

/**
 * The hand-drawn streams once graded against the ground: each one's profile is logged (where its tunnel opens, its water
 * there and at the end, its biggest fall, how far the hill over its tunnel is raised), and no open water may stand over
 * the ground beside it, which is what raised a stream onto a bank or out over a lake. The Mirrormere inflow runs fast
 * enough never to freeze over (rapids along all its open water) and is as wide as drawn, 4 blocks widening to 6.
 */
public class LoreStreamTests {
    private static final Logger LOG = LoggerFactory.getLogger("LoreStreamTests");
    // the Mirrormere inflow's drawn course, with room for its banks
    private static final int INFLOW_MIN_X = 97620, INFLOW_MAX_X = 97910, INFLOW_MIN_Z = 72090, INFLOW_MAX_Z = 72920;
    private static final int REACH = 50;
    private static final float WIDTH_SLACK = 0.5f;
    // eased banks: read this many blocks out from the water, skipping the tunnel mouth's run-in
    private static final int BANK_READ = 4, MOUTH_SKIP = 12, EASE_REACH = 32;
    private static final float BANK_SLACK = 0.01f;

    private static void seedHeights(TestContext ctx) {
        ServerWorld me = ctx.getWorld().getServer().getWorld(DimensionRegistryME.ME_WORLD_KEY);
        if (me != null) me.getChunk(0, 0);
        else MiddleEarthHeightMap.setSeed(0L);
    }

    @GameTest(maxTicks = 400)
    public void streamsSitInTheGround(TestContext ctx) {
        seedHeights(ctx);
        for (String line : LoreStreams.describe()) LOG.info(line);
        float over = LoreStreams.highestOverGround();
        LOG.info("Highest open stream water over the ground beside it: {} ({})", over, LoreStreams.highestOverGroundWhere());
        ctx.assertTrue(over <= 0.5f, "a stream's water stands " + over + " blocks over the ground beside it");
        ctx.complete();
    }

    // the river field is built off-thread and an idle server sprints through any tick wait, so wait for the build
    // itself; a failed build fails the test with its own error
    @GameTest(maxTicks = 400)
    public void mirrormereInflowRunsOpen(TestContext ctx) {
        seedHeights(ctx);
        RiverFlow.headNow();
        checkInflow(ctx);
    }

    // the pure bank rule: held in its band wherever it fully applies, flush by the water, and cutting only by the share asked
    @GameTest
    public void easedBankStaysInItsBand(TestContext ctx) {
        float bank = 100;
        for (float d = 0; d <= EASE_REACH; d += 0.25f) {
            float rise = LoreStreams.easedRise(d);
            if (d > 0) ctx.assertTrue(rise >= LoreStreams.easedRise(d - 0.25f), "the band narrows at " + d);
            for (float h = bank - 60; h <= bank + 60; h += 0.5f) {
                float g = LoreStreams.easedBank(h, bank, d, EASE_REACH, 1);
                if (d < EASE_REACH - 8) {
                    ctx.assertTrue(g <= bank + rise + BANK_SLACK, "ground " + h + " at " + d + " stays over the band: " + g);
                    if (d < LoreStreams.HOLD) ctx.assertTrue(g >= bank - BANK_SLACK, "ground " + h + " at " + d + " sits under the water: " + g);
                }
                float kept = LoreStreams.easedBank(h, bank, d, EASE_REACH, 0);
                ctx.assertTrue(kept >= Math.min(h, g) - BANK_SLACK, "with no cutting, ground " + h + " at " + d + " was cut to " + kept);
            }
        }
        ctx.assertTrue(LoreStreams.easedBank(bank + 40, bank, EASE_REACH, EASE_REACH, 1) == bank + 40, "the bank does not hand back to the hill");
        ctx.complete();
    }

    // beside every open column of the inflow, the ground out to BANK_READ blocks stands flush with the water it is graded
    // to or over it by no more than the eased rise, read on the map heights the chunks are built from; at a fall a bank
    // is graded to the higher water beside it, which is what keeps the stream in
    @GameTest(maxTicks = 400)
    public void mirrormereInflowBanksAreGentle(TestContext ctx) {
        seedHeights(ctx);
        float[] c = new float[5];
        float mouth = Float.MAX_VALUE, end = -Float.MAX_VALUE;
        for (int x = INFLOW_MIN_X; x <= INFLOW_MAX_X; x++)
            for (int z = INFLOW_MIN_Z; z <= INFLOW_MAX_Z; z++)
                if (LoreStreams.waterTop(x, z) != Integer.MIN_VALUE && LoreStreams.course(x, z, c)) {
                    mouth = Math.min(mouth, c[3]);
                    end = Math.max(end, c[3]);
                }
        ctx.assertTrue(end > mouth, "found the Mirrormere inflow's open water");
        int read = 0, bad = 0;
        int[] under = new int[BANK_READ + 1], steep = new int[BANK_READ + 1];
        String first = "none";
        for (int x = INFLOW_MIN_X; x <= INFLOW_MAX_X; x++)
            for (int z = INFLOW_MIN_Z; z <= INFLOW_MAX_Z; z++) {
                int top = LoreStreams.waterTop(x, z);
                if (top == Integer.MIN_VALUE || !LoreStreams.course(x, z, c) || c[3] < mouth + MOUTH_SKIP) continue;
                // out along the minor axis, from the channel's edge columns only
                boolean alongX = Math.abs(c[0]) < Math.abs(c[1]);
                for (int side = -1; side <= 1; side += 2) {
                    int ex = x + (alongX ? side : 0), ez = z + (alongX ? 0 : side);
                    if (LoreStreams.waterTop(ex, ez) != Integer.MIN_VALUE) continue;
                    for (int k = 1; k <= BANK_READ; k++) {
                        int bx = x + (alongX ? side * k : 0), bz = z + (alongX ? 0 : side * k);
                        // the lake it runs into is no bank: read the shore up to its water, right to the join
                        if (LoreStreams.waterTop(bx, bz) != Integer.MIN_VALUE || GeneratedWater.level(bx, bz) != Integer.MIN_VALUE) break;
                        int face = LoreStreams.bankFace(bx, bz);
                        float over = MiddleEarthChunkGenerator.DIRT_HEIGHT + MiddleEarthHeightMap.getHeight(bx, bz) - ((face == Integer.MIN_VALUE ? top : face) - 0.5f);
                        read++;
                        boolean low = over < -BANK_SLACK, high = over > LoreStreams.easedRise(k) + BANK_SLACK;
                        if (low) under[k]++;
                        if (high) steep[k]++;
                        if ((low || high) && bad++ == 0) first = bx + " " + bz + ": " + over + " over the water, " + k + " out";
                    }
                }
            }
        LOG.info("Mirrormere inflow banks (measured): {} bank columns read, {} out of the eased band (first {}); under the water by blocks out {}, too steep by blocks out {}",
                read, bad, first, Arrays.toString(Arrays.copyOfRange(under, 1, BANK_READ + 1)), Arrays.toString(Arrays.copyOfRange(steep, 1, BANK_READ + 1)));
        ctx.assertTrue(read > 0, "read no bank columns beside the inflow");
        ctx.assertTrue(bad == 0, bad + " bank columns beside the inflow stand under its water or too steeply over it, first " + first);
        ctx.complete();
    }

    // no dry column directly beside the inflow's open water has its surface block under that water's top block, so the
    // stream can't spill out of its channel anywhere, falls included
    @GameTest(maxTicks = 400)
    public void mirrormereInflowNeverSpills(TestContext ctx) {
        seedHeights(ctx);
        int w = INFLOW_MAX_X - INFLOW_MIN_X + 1, d = INFLOW_MAX_Z - INFLOW_MIN_Z + 1;
        int[] top = new int[w * d];
        for (int i = 0; i < w; i++)
            for (int k = 0; k < d; k++) top[i * d + k] = LoreStreams.waterTop(INFLOW_MIN_X + i, INFLOW_MIN_Z + k);
        int read = 0, spills = 0;
        String first = "none";
        for (int i = 1; i < w - 1; i++)
            for (int k = 1; k < d - 1; k++) {
                int x = INFLOW_MIN_X + i, z = INFLOW_MIN_Z + k;
                if (top[i * d + k] != Integer.MIN_VALUE || GeneratedWater.level(x, z) != Integer.MIN_VALUE) continue;
                int beside = Math.max(Math.max(top[(i + 1) * d + k], top[(i - 1) * d + k]), Math.max(top[i * d + k + 1], top[i * d + k - 1]));
                if (beside == Integer.MIN_VALUE) continue;
                read++;
                // the water's top block lies a block under its face; the ground's surface block is its height taken whole
                int surface = (int) Math.floor(MiddleEarthChunkGenerator.DIRT_HEIGHT + MiddleEarthHeightMap.getHeight(x, z));
                if (surface < beside - 1 && spills++ == 0) first = x + " " + z + ": surface " + surface + " beside water at " + (beside - 1);
            }
        LOG.info("Mirrormere inflow spill check (measured): {} dry columns beside open water, {} under it (first {})", read, spills, first);
        ctx.assertTrue(read > 0, "read no dry columns beside the inflow");
        ctx.assertTrue(spills == 0, spills + " dry columns beside the inflow lie under its water, first " + first);
        ctx.complete();
    }

    // every open column is rapids; over each whole 50-block reach the columns come to the drawn width
    private static void checkInflow(TestContext ctx) {
        float[] c = new float[5];
        // per reach: open columns, the sum of each column's major-axis share, the sum of the drawn widths
        TreeMap<Integer, double[]> reaches = new TreeMap<>();
        int open = 0, notRapids = 0;
        String firstSlow = "none";
        for (int x = INFLOW_MIN_X; x <= INFLOW_MAX_X; x++) {
            for (int z = INFLOW_MIN_Z; z <= INFLOW_MAX_Z; z++) {
                if (LoreStreams.waterTop(x, z) == Integer.MIN_VALUE || !LoreStreams.course(x, z, c)) continue;
                open++;
                RiverIce.Water kind = RiverIce.classify(x, z);
                if (kind != RiverIce.Water.RAPIDS && notRapids++ == 0)
                    firstSlow = x + " " + z + " (" + kind + ", speed " + RiverFlow.speed(x, z) + ")";
                double[] r = reaches.computeIfAbsent((int) Math.floor(c[3] / REACH), k -> new double[3]);
                r[0]++;
                r[1] += Math.max(Math.abs(c[0]), Math.abs(c[1]));
                r[2] += 2 * c[4];
            }
        }
        ctx.assertTrue(open > 0, "found the Mirrormere inflow's open water");
        StringBuilder line = new StringBuilder();
        String narrow = null;
        // the first and last reaches are cut by the tunnel's mouth and the lake; the rest must be whole
        int first = reaches.firstKey(), last = reaches.lastKey();
        for (var e : reaches.entrySet()) {
            double[] r = e.getValue();
            // a reach holds width x (major-axis steps) columns, and its steps are its length times the mean share
            double width = r[0] * r[0] / (REACH * r[1]), drawn = r[2] / r[0];
            line.append(e.getKey() * REACH).append(": ").append(String.format(Locale.ROOT, "%.1f/%.1f", width, drawn)).append("; ");
            if (e.getKey() != first && e.getKey() != last && width < drawn - WIDTH_SLACK && narrow == null)
                narrow = "reach from " + e.getKey() * REACH + " is " + width + " wide, drawn " + drawn;
        }
        LOG.info("Mirrormere inflow (measured): {} open columns, {} not rapids (first {}); width/drawn per {}-block reach: {}",
                open, notRapids, firstSlow, REACH, line);
        ctx.assertTrue(notRapids == 0, notRapids + " open columns of the Mirrormere inflow are not rapids, first at " + firstSlow);
        ctx.assertTrue(narrow == null, "the Mirrormere inflow is narrower than drawn: " + narrow);
        ctx.complete();
    }
}

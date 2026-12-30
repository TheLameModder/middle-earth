package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.sevenstars.middleearth.features.generation.biomes.surface.LoreLakes;
import net.sevenstars.middleearth.features.generation.chunkgen.MiddleEarthChunkGenerator;
import net.sevenstars.middleearth.features.generation.chunkgen.map.LakeOutlets;
import net.sevenstars.middleearth.features.generation.chunkgen.map.LakeShelf;
import net.sevenstars.middleearth.features.generation.chunkgen.map.LoreStreams;
import net.sevenstars.middleearth.features.generation.chunkgen.map.MiddleEarthHeightMap;
import net.sevenstars.middleearth.features.generation.chunkgen.map.ShoreSpread;
import net.sevenstars.middleearth.features.generation.dimension.DimensionRegistryME;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The graded shore round a lore lake: the pure band rule, Mirrormere's shelf read on the map heights the chunks are
 * built from, the lake's water left as it is, the inflow ending level with the lake, and the outlet stepping down a
 * block at a time.
 */
public class LakeShelfTests {
    private static final Logger LOG = LoggerFactory.getLogger("LakeShelfTests");
    private static final float REACH = 56, SLACK = 0.01f;
    // blocks either side of the inflow's line, where its own eased banks grade the ground against the stream instead
    private static final float INFLOW_SKIP = 40;
    // a column in Mirrormere's water, to have the lake levelled and its outlets walked
    private static final int LAKE_X = 97665, LAKE_Z = 72970;

    private static void seedHeights(TestContext ctx) {
        ServerWorld me = ctx.getWorld().getServer().getWorld(DimensionRegistryME.ME_WORLD_KEY);
        if (me != null) me.getChunk(0, 0);
        else MiddleEarthHeightMap.setSeed(0L);
    }

    // flush at the edge, 1:4 then 1:2, cut and filled into the band while it fully applies, handed back by the reach
    @GameTest
    public void shelfBandHoldsItsShape(TestContext ctx) {
        ctx.assertTrue(LakeShelf.rise(0) == 0 && LakeShelf.rise(LakeShelf.GENTLE_TO) == 1.5f && LakeShelf.rise(LakeShelf.STEEP_TO) == 10.5f,
                "the rise is not 1:4 to " + LakeShelf.GENTLE_TO + " and 1:2 to " + LakeShelf.STEEP_TO);
        float bank = 0;
        for (float d = 0; d <= REACH + 4; d += 0.25f) {
            if (d > 0) ctx.assertTrue(LakeShelf.rise(d) >= LakeShelf.rise(d - 0.25f), "the band narrows at " + d);
            for (float h = -20; h <= 40; h += 0.5f) {
                float g = LakeShelf.band(h, bank, d, REACH);
                if (d < LakeShelf.STEEP_TO) {
                    ctx.assertTrue(g <= bank + LakeShelf.rise(d) + SLACK, "ground " + h + " at " + d + " stands over the band: " + g);
                    float lo = bank - Math.max(0, d - LakeShelf.HOLD) / 2;
                    ctx.assertTrue(g >= lo - SLACK, "ground " + h + " at " + d + " sits under the band: " + g);
                }
                if (d >= REACH) ctx.assertTrue(g == h, "the shelf does not hand back to the land at " + d);
            }
        }
        ctx.complete();
    }

    // the water the chunk generator fills over a lake's box on the finished heights, its shore spread included, row by row
    // in z; Integer.MIN_VALUE on dry ground. Read over the box and the spread's reach round it, as the generator reads it.
    private static int[] generatedWater(LoreLakes.Lake lake) {
        int pad = ShoreSpread.PASSES, w = lake.maxX() - lake.minX() + 1, h = lake.maxZ() - lake.minZ() + 1;
        int pw = w + 2 * pad, ph = h + 2 * pad;
        int[] own = new int[pw * ph];
        float[] ground = new float[pw * ph];
        for (int k = 0; k < ph; k++)
            for (int i = 0; i < pw; i++) {
                int x = lake.minX() - pad + i, z = lake.minZ() - pad + k, at = k * pw + i;
                int level = Math.max(MiddleEarthHeightMap.waterHeight(MiddleEarthHeightMap.getBiomeFromMap(x, z), x, z), MiddleEarthHeightMap.riverWaterY(x, z));
                ground[at] = MiddleEarthChunkGenerator.DIRT_HEIGHT + MiddleEarthHeightMap.getHeight(x, z);
                own[at] = ground[at] < level ? level : Integer.MIN_VALUE;
            }
        int[] spread = ShoreSpread.spread(own, ground, pw, ph, pad);
        int[] out = new int[w * h];
        for (int k = 0; k < h; k++) System.arraycopy(spread, (k + pad) * pw + pad, out, k * w, w);
        return out;
    }

    // every dry column within STEEP_TO of the lake's or its outlet's water, whatever its paint, stands flush with that
    // water or over it by no more than the band's rise; the distance is measured here from the generated water itself,
    // shore spread included
    @GameTest(maxTicks = 400)
    public void mirrormereShelfIsGentle(TestContext ctx) {
        seedHeights(ctx);
        LoreLakes.Lake lake = mirrormere();
        ctx.assertTrue(lake != null && lake.shore() != null, "Mirrormere has no shore in lore_lakes.json");
        int w = lake.maxX() - lake.minX() + 1, h = lake.maxZ() - lake.minZ() + 1;
        int[] level = generatedWater(lake);
        boolean[] wet = new boolean[w * h];
        for (int k = 0; k < h; k++)
            for (int i = 0; i < w; i++) {
                int at = k * w + i;
                boolean stream = LoreStreams.waterTop(lake.minX() + i, lake.minZ() + k) != Integer.MIN_VALUE;
                wet[at] = level[at] != Integer.MIN_VALUE || stream;
                if (stream) level[at] = Integer.MIN_VALUE;
            }
        float[] dist = LakeShelf.distances(level, w, h);
        int read = 0, under = 0, steep = 0;
        String first = "none";
        for (int k = 0; k < h; k++)
            for (int i = 0; i < w; i++) {
                int x = lake.minX() + i, z = lake.minZ() + k, at = k * w + i;
                float d = dist[at] - 1;
                if (wet[at] || d >= LakeShelf.STEEP_TO || level[at] == Integer.MIN_VALUE || LoreStreams.distanceToCourse(x, z) < INFLOW_SKIP) continue;
                // 0 where the ground's top block stands at the water's top block, so the water can't spill over it
                float over = MiddleEarthChunkGenerator.DIRT_HEIGHT + MiddleEarthHeightMap.getHeight(x, z) - (level[at] + 0.5f);
                float lo = -Math.max(0, d - LakeShelf.HOLD) / 2;
                read++;
                boolean low = over < lo - SLACK, high = over > LakeShelf.rise(d) + SLACK;
                if (low) under++;
                if (high) steep++;
                if ((low || high) && under + steep == 1) first = x + " " + z + ": " + over + " over the water, " + d + " out";
            }
        LOG.info("Mirrormere shelf (measured): {} dry columns within {} of the water read, {} under the band, {} over it (first {})",
                read, LakeShelf.STEEP_TO, under, steep, first);
        ctx.assertTrue(read > 0, "read no shelf columns round Mirrormere");
        ctx.assertTrue(under + steep == 0, under + " shelf columns round Mirrormere lie under its band and " + steep + " stand over it, first " + first);
        ctx.complete();
    }

    // the shelf neither drains nor floods a column: the lake's box holds water in exactly the columns it held before the
    // shelf graded the ground, shore spread included on both sides, the inflow's own water left out
    @GameTest(maxTicks = 400)
    public void mirrormereShelfKeepsItsWater(TestContext ctx) {
        seedHeights(ctx);
        LoreLakes.Lake lake = mirrormere();
        ctx.assertTrue(lake != null && lake.shore() != null, "Mirrormere has no shore in lore_lakes.json");
        int[] after = generatedWater(lake);
        int w = lake.maxX() - lake.minX() + 1, before = 0, lost = 0, gained = 0;
        String first = "none";
        for (int x = lake.minX(); x <= lake.maxX(); x++)
            for (int z = lake.minZ(); z <= lake.maxZ(); z++) {
                if (LoreStreams.waterTop(x, z) != Integer.MIN_VALUE) continue;
                boolean was = LakeShelf.waterBefore(x, z), is = after[(z - lake.minZ()) * w + (x - lake.minX())] != Integer.MIN_VALUE;
                if (was) before++;
                if (was && !is) lost++;
                if (is && !was) gained++;
                if (was != is && lost + gained == 1) first = x + " " + z + (was ? " lost" : " gained");
            }
        LOG.info("Mirrormere shelf (measured): {} water columns in the lake's box before the shelf, {} lost, {} gained (first {})",
                before, lost, gained, first);
        ctx.assertTrue(before > 0, "found no water in Mirrormere's box");
        ctx.assertTrue(lost + gained == 0, lost + " water columns lost and " + gained + " gained round Mirrormere, first " + first);
        ctx.complete();
    }

    // the inflow's last open column has its water face at the lake's: its top block level with the lake's, not under it
    @GameTest(maxTicks = 400)
    public void mirrormereInflowEndsLevelWithTheLake(TestContext ctx) {
        seedHeights(ctx);
        LoreLakes.Lake lake = mirrormere();
        ctx.assertTrue(lake != null && lake.shore() != null, "Mirrormere has no shore in lore_lakes.json");
        float[] c = new float[5];
        float end = -Float.MAX_VALUE;
        int ex = 0, ez = 0;
        for (int x = lake.minX(); x <= lake.maxX(); x++)
            for (int z = lake.minZ(); z <= lake.maxZ(); z++)
                if (LoreStreams.waterTop(x, z) != Integer.MIN_VALUE && LoreStreams.course(x, z, c) && c[3] > end) {
                    end = c[3];
                    ex = x;
                    ez = z;
                }
        ctx.assertTrue(end > -Float.MAX_VALUE, "found no open water of the inflow in Mirrormere's box");
        int face = LoreStreams.waterTop(ex, ez), level = LakeShelf.shelfLevel(ex, ez);
        LOG.info("Mirrormere inflow (measured): last open column x {}, z {}, {} blocks along, water face {}, lake level {}", ex, ez, end, face, level);
        ctx.assertTrue(level != Integer.MIN_VALUE, "no lake level beside the inflow's last open column");
        ctx.assertTrue(face == level + 1, "the inflow ends with its water face at " + face + ", the lake's is " + (level + 1));
        ctx.complete();
    }

    // each of Mirrormere's walked outlets falls by at most its own fall step from one step to the next
    @GameTest(maxTicks = 400)
    public void mirrormereOutletStepsByOne(TestContext ctx) {
        seedHeights(ctx);
        LoreLakes.Lake lake = mirrormere();
        ctx.assertTrue(lake != null && lake.shore() != null, "Mirrormere has no shore in lore_lakes.json");
        MiddleEarthHeightMap.waterHeight(MiddleEarthHeightMap.getBiomeFromMap(LAKE_X, LAKE_Z), LAKE_X, LAKE_Z);
        float fall = lake.shore().fallStep();
        int found = 0, bad = 0;
        for (LakeOutlets.Outlet o : LakeOutlets.outlets()) {
            if (LoreLakes.shoreAt(o.lakeX(), o.lakeZ()) != lake) continue;
            found++;
            float[] w = o.water();
            for (int i = 1; i < w.length; i++)
                if (w[i - 1] - w[i] > fall + 1e-3f) {
                    bad++;
                    LOG.info("Mirrormere outlet at x {}, z {} steps from {} to {} at step {}", o.mouthX(), o.mouthZ(), w[i - 1], w[i], i);
                }
            LOG.info("Mirrormere outlet (measured) at x {}, z {}: {} steps, water {} down to {}, {}{}", o.mouthX(), o.mouthZ(), w.length,
                    w[0], w[w.length - 1], o.joined() ? "joins the bake" : "ends unjoined", o.capped() ? ", at the step cap" : "");
        }
        ctx.assertTrue(found > 0, "no outlet walked from Mirrormere");
        ctx.assertTrue(bad == 0, bad + " steps down Mirrormere's outlets fall more than " + fall);
        ctx.complete();
    }

    private static LoreLakes.Lake mirrormere() {
        for (LoreLakes.Lake lake : LoreLakes.lakes())
            if (lake.name().equals("mirrormere")) return lake;
        return null;
    }
}

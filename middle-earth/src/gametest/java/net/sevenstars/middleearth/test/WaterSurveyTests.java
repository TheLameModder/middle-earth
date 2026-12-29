package net.sevenstars.middleearth.test;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.source.BiomeCoords;
import net.minecraft.world.biome.source.BiomeSource;
import net.minecraft.world.biome.source.util.MultiNoiseUtil;
import net.sevenstars.middleearth.common.weather.Climate;
import net.sevenstars.middleearth.features.generation.chunkgen.MiddleEarthChunkGenerator;
import net.sevenstars.middleearth.features.generation.chunkgen.map.GeneratedWater;
import net.sevenstars.middleearth.features.generation.chunkgen.map.LoreStreams;
import net.sevenstars.middleearth.features.generation.chunkgen.map.MiddleEarthHeightMap;
import net.sevenstars.middleearth.features.generation.dimension.DimensionRegistryME;
import net.sevenstars.middleearth.features.generation.map.MiddleEarthMapConfigs;
import net.sevenstars.middleearth.features.generation.map.MiddleEarthMapRuntime;
import net.sevenstars.middleearth.features.water.RiverFlow;
import net.sevenstars.middleearth.features.water.ice.RiverIce;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Gated, read-only water surveys for the Mirrormere, shore and ice work: the Mirrormere inflow's profile, the slopes
 * round Mirrormere, and shore biomes cut off from their water. They read the map, the relief and the biome source,
 * no chunks beyond the one that seeds the heightmap, and write CSVs to the run folder. The whole-map shore scan runs a band
 * of rows a tick. Off unless -Dmiddleearth.waterSurvey=true.
 */
public class WaterSurveyTests {
    private static final Logger LOG = LoggerFactory.getLogger("middle-earth-water-survey");
    private static final String STREAM = "Mirrormere inflow";
    private static final int WAIT = 2400, POLL = 20;
    private static final float SAMPLE_STEP = 4f;
    private static final int ACROSS = 12, BANK_OUT = 3;
    // Mirrormere: found from its water at its level round the inflow's mouth, then read along bearings from its middle
    private static final int MOUTH_X = 97638, MOUTH_Z = 72902, MERE_LEVEL = 190, MERE_SEARCH = 800, MERE_STEP = 4;
    private static final int BEARINGS = 16, MERE_REACH = 900, BANK_REACH = 96, SLOPE_STEP = 4;
    // shores: the coarse pass over the map, then the walk from each shore cell to its water
    private static final int COARSE = 32, WALK_STEP = 2, WALK_REACH = 64, DIRECTIONS = 8, ROW_BAND = 12_000;
    // rows scanned per tick; the default map (192000 blocks) takes 300 ticks, and the test allows twice that
    private static final int BAND_BLOCKS = 640, SCAN_TICKS = 600;

    private static boolean enabled() {
        return Boolean.getBoolean("middleearth.waterSurvey");
    }

    private static ServerWorld middleEarth(TestContext ctx) {
        ServerWorld me = ctx.getWorld().getServer().getWorld(DimensionRegistryME.ME_WORLD_KEY);
        if (me != null) me.getChunk(0, 0);
        else MiddleEarthHeightMap.setSeed(0L);
        return me;
    }

    private static float ground(int x, int z) {
        return MiddleEarthChunkGenerator.DIRT_HEIGHT + MiddleEarthHeightMap.getHeight(x, z);
    }

    private static String fmt(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    // ---- the Mirrormere inflow, every 4 blocks from source to mouth ----

    @GameTest(maxTicks = WAIT + 200)
    public void mirrormereStreamProfile(TestContext ctx) {
        if (!enabled()) {
            ctx.complete();
            return;
        }
        middleEarth(ctx);
        awaitFlow(ctx, 0, () -> writeStreamProfile(ctx));
    }

    private static void awaitFlow(TestContext ctx, int waited, Runnable then) {
        if (RiverFlow.ready()) {
            then.run();
            return;
        }
        ctx.assertTrue(waited < WAIT, "the river field was not traced within " + WAIT + " ticks");
        ctx.waitAndRun(POLL, () -> awaitFlow(ctx, waited + POLL, then));
    }

    private static void writeStreamProfile(TestContext ctx) {
        List<float[]> points = streamPoints(STREAM);
        ctx.assertTrue(points.size() > 1, "found the " + STREAM + " in lore_streams.json");
        List<String> rows = new ArrayList<>();
        rows.add("along,x,z,water_top,width,bank_left,bank_right,speed,class,coldest_water_c");
        Map<RiverIce.Water, Integer> classes = new EnumMap<>(RiverIce.Water.class);
        int minWidth = Integer.MAX_VALUE, open = 0;
        float minSpeed = Float.MAX_VALUE, coldest = Float.MAX_VALUE, along = 0;
        for (int i = 1; i < points.size(); i++) {
            float[] a = points.get(i - 1), b = points.get(i);
            float dx = b[0] - a[0], dz = b[1] - a[1], len = (float) Math.hypot(dx, dz);
            if (len < 1e-3f) continue;
            float nx = -dz / len, nz = dx / len;
            for (float t = 0; t < len; t += SAMPLE_STEP) {
                int x = Math.round(a[0] + dx * t / len), z = Math.round(a[1] + dz * t / len);
                int top = LoreStreams.waterTop(x, z);
                int width = 0;
                for (int s = -ACROSS; s <= ACROSS; s++) if (LoreStreams.stream(Math.round(x + nx * s), Math.round(z + nz * s))) width++;
                float left = ground(Math.round(x + nx * (width / 2f + BANK_OUT)), Math.round(z + nz * (width / 2f + BANK_OUT)));
                float right = ground(Math.round(x - nx * (width / 2f + BANK_OUT)), Math.round(z - nz * (width / 2f + BANK_OUT)));
                float speed = RiverFlow.speed(x, z);
                RiverIce.Water kind = RiverIce.classify(x, z);
                float cold = top == Integer.MIN_VALUE ? Float.NaN : Climate.coldestMonth(x, top, z);
                rows.add(fmt(along + t) + "," + x + "," + z + "," + (top == Integer.MIN_VALUE ? "" : top) + "," + width + "," + fmt(left) + ","
                        + fmt(right) + "," + fmt(speed) + "," + kind + "," + (Float.isNaN(cold) ? "" : fmt(cold)));
                if (top == Integer.MIN_VALUE) continue;
                open++;
                minWidth = Math.min(minWidth, width);
                minSpeed = Math.min(minSpeed, speed);
                coldest = Math.min(coldest, cold);
                classes.merge(kind, 1, Integer::sum);
            }
            along += len;
        }
        write(ctx, "mirrormere_stream.csv", rows);
        LOG.info("Mirrormere stream (measured): {} blocks, {} open-water samples, narrowest {} blocks, slowest {}, classes {}, coldest-month water {} C",
                fmt(along), open, minWidth, fmt(minSpeed), classes, fmt(coldest));
        ctx.assertTrue(open > 0, "the stream has open water");
        ctx.complete();
    }

    // the stream's drawn course, read from the shipped json
    private static List<float[]> streamPoints(String name) {
        List<float[]> out = new ArrayList<>();
        try (InputStream in = WaterSurveyTests.class.getResourceAsStream("/assets/middle-earth/relief/lore_streams.json")) {
            if (in == null) return out;
            JsonObject doc = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (JsonElement e : doc.getAsJsonArray("streams")) {
                JsonObject s = e.getAsJsonObject();
                if (!name.equals(s.get("name").getAsString())) continue;
                for (JsonElement p : s.getAsJsonArray("points")) {
                    JsonArray xyz = p.getAsJsonArray();
                    out.add(new float[]{xyz.get(0).getAsFloat(), xyz.get(1).getAsFloat(), xyz.get(2).getAsFloat()});
                }
            }
        } catch (IOException e) {
            LOG.warn("Could not read lore_streams.json", e);
        }
        return out;
    }

    // ---- the slopes round Mirrormere ----

    @GameTest(maxTicks = 200)
    public void mirrormereBanks(TestContext ctx) {
        if (!enabled()) {
            ctx.complete();
            return;
        }
        middleEarth(ctx);
        long sumX = 0, sumZ = 0;
        int cells = 0;
        for (int x = MOUTH_X - MERE_SEARCH; x <= MOUTH_X + MERE_SEARCH; x += MERE_STEP)
            for (int z = MOUTH_Z - MERE_SEARCH; z <= MOUTH_Z + MERE_SEARCH; z += MERE_STEP)
                if (GeneratedWater.level(x, z) == MERE_LEVEL) {
                    sumX += x;
                    sumZ += z;
                    cells++;
                }
        ctx.assertTrue(cells > 0, "found Mirrormere's water at y " + MERE_LEVEL + " near the inflow's mouth");
        int mereX = (int) (sumX / cells), mereZ = (int) (sumZ / cells);
        LOG.info("Mirrormere (measured): {} water cells of {}x{} at y {}, about {} square blocks, middle at {} {}",
                cells, MERE_STEP, MERE_STEP, MERE_LEVEL, cells * MERE_STEP * MERE_STEP, mereX, mereZ);
        List<String> rows = new ArrayList<>();
        rows.add("bearing_deg,shore_x,shore_z,distance,ground_y,rise_over_level,slope_last_4");
        List<String> summary = new ArrayList<>();
        for (int b = 0; b < BEARINGS; b++) {
            double angle = Math.PI * 2 * b / BEARINGS, cx = Math.cos(angle), cz = Math.sin(angle);
            // out through the water to where it ends: the middle of a bent lake may itself be dry
            int shore = -1;
            boolean wet = false;
            for (int r = 0; r < MERE_REACH && shore < 0; r++) {
                boolean here = GeneratedWater.level((int) Math.round(mereX + cx * r), (int) Math.round(mereZ + cz * r)) == MERE_LEVEL;
                if (here) wet = true;
                else if (wet) shore = r;
            }
            if (shore < 0) {
                summary.add(b * 360 / BEARINGS + ": no shore within " + MERE_REACH);
                continue;
            }
            int sx = (int) Math.round(mereX + cx * shore), sz = (int) Math.round(mereZ + cz * shore);
            float last = ground(sx, sz), steepAt = -1, maxSlope = 0;
            for (int d = 0; d <= BANK_REACH; d += SLOPE_STEP) {
                float g = ground((int) Math.round(sx + cx * d), (int) Math.round(sz + cz * d));
                float slope = d == 0 ? 0 : (g - last) / SLOPE_STEP;
                if (steepAt < 0 && slope >= 1) steepAt = d;
                maxSlope = Math.max(maxSlope, slope);
                rows.add(b * 360 / BEARINGS + "," + sx + "," + sz + "," + d + "," + fmt(g) + "," + fmt(g - MERE_LEVEL) + "," + fmt(slope));
                last = g;
            }
            summary.add(b * 360 / BEARINGS + ": shore " + shore + " out, steepest " + fmt(maxSlope) + ", first 1:1 at " + (steepAt < 0 ? "none" : (int) steepAt));
        }
        write(ctx, "mirrormere_banks.csv", rows);
        LOG.info("Mirrormere banks (measured), bearing: shore distance from the centre, steepest rise per block, first 1:1 from the shore: {}", summary);
        ctx.complete();
    }

    // ---- shore biomes cut off from their water ----

    @GameTest(maxTicks = SCAN_TICKS + 100)
    public void shoreGapScan(TestContext ctx) {
        if (!enabled()) {
            ctx.complete();
            return;
        }
        ServerWorld me = middleEarth(ctx);
        if (me == null) {
            LOG.info("Shore gap scan skipped: no Middle-earth world in this run");
            ctx.complete();
            return;
        }
        ctx.assertTrue(MiddleEarthMapConfigs.FULL_MAP_SIZE / BAND_BLOCKS < SCAN_TICKS, "the map is too large to scan in " + SCAN_TICKS + " ticks");
        ShoreScan scan = new ShoreScan(me.getChunkManager().getChunkGenerator().getBiomeSource(),
                me.getChunkManager().getNoiseConfig().getMultiNoiseSampler());
        scanBand(ctx, scan, 0);
    }

    // one band of rows a tick, so no single tick runs long enough for the server's watchdog
    private static void scanBand(TestContext ctx, ShoreScan scan, int z0) {
        int size = MiddleEarthMapConfigs.FULL_MAP_SIZE, z1 = Math.min(size, z0 + BAND_BLOCKS);
        long bandStart = System.nanoTime();
        for (int z = z0; z < z1; z += COARSE) {
            for (int x = 0; x < size; x += COARSE) {
                String painted = paintedShore(x, z);
                if (painted != null) checkShore(scan.biomes, scan.sampler, painted, x, z, scan.rows, scan.byBiome);
            }
            if (z % ROW_BAND == 0) TerrainDumpTests.dropRegions(MiddleEarthMapRuntime.getInstance());
        }
        long bandMs = (System.nanoTime() - bandStart) / 1_000_000L;
        if (bandMs > scan.slowestBandMs) {
            scan.slowestBandMs = bandMs;
            scan.slowestBandZ = z0;
        }
        if (z1 < size) {
            ctx.waitAndRun(1, () -> scanBand(ctx, scan, z1));
            return;
        }
        write(ctx, "shore_gaps.csv", scan.rows);
        int gaps = 0, checked = 0;
        StringBuilder line = new StringBuilder();
        for (Map.Entry<String, int[]> e : scan.byBiome.entrySet()) {
            int[] v = e.getValue();
            checked += v[0];
            gaps += v[1];
            line.append(e.getKey()).append(' ').append(v[1]).append('/').append(v[0]).append(" (lost ").append(v[2]).append(", widest ").append(v[3]).append("); ");
        }
        LOG.info("Shore gaps (measured): {} of {} shore cells (every {} blocks, water within {}) have another biome between them and their water; {} s, slowest band {} ms (z {}). By biome: {}",
                gaps, checked, COARSE, WALK_REACH, (System.nanoTime() - scan.started) / 1_000_000_000L, scan.slowestBandMs, scan.slowestBandZ, line);
        ctx.complete();
    }

    private static final class ShoreScan {
        final BiomeSource biomes;
        final MultiNoiseUtil.MultiNoiseSampler sampler;
        final List<String> rows = new ArrayList<>();
        final Map<String, int[]> byBiome = new TreeMap<>(); // checked, gaps, lost, widest gap
        final long started = System.nanoTime();
        long slowestBandMs;
        int slowestBandZ;

        ShoreScan(BiomeSource biomes, MultiNoiseUtil.MultiNoiseSampler sampler) {
            this.biomes = biomes;
            this.sampler = sampler;
            rows.add("shore_biome,x,z,own_surface_biome,water_distance,gap_blocks,gap_biome");
        }
    }

    // a painted shore, riverside, beach or coast biome's path, else null
    private static String paintedShore(int x, int z) {
        var painted = MiddleEarthHeightMap.getBiomeFromMap(x, z);
        if (painted == null || painted.getBiomeKey() == null) return null;
        String path = painted.getBiomeKey().getValue().getPath();
        return isShore(path) ? path : null;
    }

    // finds a shore cell's nearest water, then walks the line to it: anything on the way that is neither shore nor water is a gap
    private static void checkShore(BiomeSource biomes, MultiNoiseUtil.MultiNoiseSampler sampler, String painted, int x, int z,
                                   List<String> rows, Map<String, int[]> byBiome) {
        int bestDistance = Integer.MAX_VALUE;
        double bx = 0, bz = 0;
        for (int d = 0; d < DIRECTIONS; d++) {
            double angle = Math.PI * 2 * d / DIRECTIONS, cx = Math.cos(angle), cz = Math.sin(angle);
            for (int r = WALK_STEP; r <= WALK_REACH && r < bestDistance; r += WALK_STEP) {
                if (GeneratedWater.level((int) Math.round(x + cx * r), (int) Math.round(z + cz * r)) == Integer.MIN_VALUE) continue;
                bestDistance = r;
                bx = cx;
                bz = cz;
                break;
            }
        }
        if (bestDistance == Integer.MAX_VALUE) return; // no water within reach: a shore by a dry bed, not this check
        int[] tally = byBiome.computeIfAbsent(painted, k -> new int[4]);
        tally[0]++;
        String own = surface(biomes, sampler, x, z);
        boolean lost = !isShore(own) && !isWet(own);
        if (lost) tally[2]++;
        int gap = 0;
        String between = "";
        for (int r = WALK_STEP; r < bestDistance; r += WALK_STEP) {
            String here = surface(biomes, sampler, (int) Math.round(x + bx * r), (int) Math.round(z + bz * r));
            if (isShore(here) || isWet(here)) continue;
            gap += WALK_STEP;
            between = here;
        }
        if (gap == 0 && !lost) return;
        if (gap > 0) tally[1]++;
        tally[3] = Math.max(tally[3], gap);
        rows.add(painted + "," + x + "," + z + "," + own + "," + bestDistance + "," + gap + "," + between);
    }

    private static String surface(BiomeSource biomes, MultiNoiseUtil.MultiNoiseSampler sampler, int x, int z) {
        int y = (int) ground(x, z);
        RegistryEntry<Biome> b = biomes.getBiome(BiomeCoords.fromBlock(x), BiomeCoords.fromBlock(y), BiomeCoords.fromBlock(z), sampler);
        return b.getKey().map(RegistryKey::getValue).map(net.minecraft.util.Identifier::getPath).orElse("?");
    }

    private static boolean isShore(String path) {
        return path.contains("shores") || path.contains("riverside") || path.contains("beach") || path.contains("coast");
    }

    private static boolean isWet(String path) {
        return path.contains("river") || path.contains("lake") || path.contains("pond") || path.contains("ocean") || path.contains("sea")
                || path.contains("marsh") || path.contains("swamp") || path.contains("delta") || path.contains("stream") || path.contains("water");
    }

    private static void write(TestContext ctx, String name, List<String> rows) {
        try {
            Files.write(Path.of(name), rows);
        } catch (IOException e) {
            LOG.error("Could not write {}", name, e);
            ctx.assertTrue(false, "could not write " + name);
        }
    }
}

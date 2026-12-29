package net.sevenstars.middleearth.features.generation.chunkgen.map;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.registry.RegistryKey;
import net.minecraft.world.biome.Biome;
import net.sevenstars.middleearth.features.generation.biomes.surface.MapBasedCustomBiome;
import net.sevenstars.middleearth.features.generation.chunkgen.MiddleEarthChunkGenerator;
import net.sevenstars.middleearth.features.generation.map.MiddleEarthMapConfigs;
import net.sevenstars.middleearth.features.generation.map.MiddleEarthMapUtils;
import net.sevenstars.middleearth.features.generation.map.RiverChannels;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.Arrays;
import java.util.List;
import java.util.PriorityQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicReferenceArray;

/**
 * Levels for lifted lakes and wetlands, one body at a time. The relief's water lift is blended between 32-block cells,
 * so on its own a lake comes out at many levels and a marsh stands in walls over lower ground. Here each body (the
 * connected cells of painted standing water, or of a wetland biome) is filled as a whole: a wetland keeps each cell's
 * own lifted level as its pools, but no cell holds water above the lowest way out of it (priority flood over the relief),
 * over a dry rim cell's ground or into a graded river beside it. A lake takes the most common lifted level among its
 * cells, flooded the same way, and then stands as one sheet at the lowest level that leaves. Rivers and other standing
 * water never lower a lake; it is the other way round. Bodies with no lifted cell keep their biome's level.
 * <p>
 * Worked out on first use from map data alone, so the result never depends on which thread or chunk came first. A body
 * is keyed by its lowest cell; the first thread to claim that key levels it with no lock held while others wanting the
 * same body wait on its future, and threads on other bodies carry on. Levels are kept per 64x64-cell tile and published
 * with release writes once the whole body is done, after its outlets.
 */
public final class StandingWater {
    private static final Logger LOGGER = LoggerFactory.getLogger("middle-earth/water");
    static final int CELL = 32;
    private static final int TILE = 64;
    private static final int MAX_CELLS = 250_000;
    private static final float LIFTED = 0.5f;
    private static final long SLOW_LEVEL_MS = 250;
    // tile values: 0 not worked out yet, NONE no treated body, otherwise level + OFFSET
    private static final short NONE = 1;
    private static final int OFFSET = 2048;
    private static final VarHandle SLOT = MethodHandles.arrayElementVarHandle(short[].class);
    private static final int TILES_ACROSS = (cells() + TILE - 1) / TILE;
    private static final AtomicReferenceArray<short[]> TILES = new AtomicReferenceArray<>(TILES_ACROSS * TILES_ACROSS);
    // one future per body, kept once done so a late thread joins it rather than levelling the body again
    private static final ConcurrentHashMap<Integer, CompletableFuture<Void>> CLAIMS = new ConcurrentHashMap<>();
    private static final ConcurrentLinkedQueue<Body> BODIES = new ConcurrentLinkedQueue<>();
    private static final int[] DI = {1, -1, 0, 0}, DK = {0, 0, 1, -1};
    private static volatile WaterTestHooks.Hook testHook;

    private enum Kind { LAKE, WETLAND }

    /** One treated body, for the water survey, placed at its key (lowest) cell. */
    public record Body(String biome, int x, int z, int cells, int target, int lowest, int highest, boolean wetland) {
    }

    // the connected cells of one body, walked from map data
    private record Members(Kind kind, IntArrayList cells, Int2IntOpenHashMap index, int key, boolean lifted) {
    }

    private StandingWater() {
    }

    static int cells() {
        return MiddleEarthMapConfigs.FULL_MAP_SIZE / CELL;
    }

    /**
     * The body level for a column whose biome is standing water, or Integer.MIN_VALUE where none applies (not a lifted
     * lake or wetland, or the column's own biome isn't one).
     */
    static int level(MapBasedCustomBiome biome, int x, int z) {
        if (!ReliefLayer.ENABLED || kind(biome.getBiomeKey(), MiddleEarthHeightMap.riverBlue(x, z)) == null) return Integer.MIN_VALUE;
        return nearest(x, z);
    }

    /** The level of the nearest treated body cell within one cell of a column, whatever the column's biome. */
    static int nearest(int x, int z) {
        int ci = Math.floorDiv(x, CELL), ck = Math.floorDiv(z, CELL);
        int own = cell(ci, ck);
        if (own != Integer.MIN_VALUE) return own;
        int best = Integer.MIN_VALUE;
        long bestD = Long.MAX_VALUE;
        for (int o = 0; o < 9; o++) {
            int a = ci + o % 3 - 1, b = ck + o / 3 - 1;
            int v = o == 4 ? Integer.MIN_VALUE : cell(a, b);
            if (v == Integer.MIN_VALUE) continue;
            long ex = (long) a * CELL + CELL / 2 - x, ez = (long) b * CELL + CELL / 2 - z;
            long d = ex * ex + ez * ez;
            if (d < bestD) {
                bestD = d;
                best = v;
            }
        }
        return best;
    }

    /** Whether any treated body cell lies within one cell of a column (working out any body found there first). */
    static boolean near(int x, int z) {
        return near(x, z, 1);
    }

    /** Whether any treated body cell lies within this many cells of a column. */
    static boolean near(int x, int z, int cells) {
        int ci = Math.floorDiv(x, CELL), ck = Math.floorDiv(z, CELL);
        for (int dk = -cells; dk <= cells; dk++)
            for (int di = -cells; di <= cells; di++) if (cell(ci + di, ck + dk) != Integer.MIN_VALUE) return true;
        return false;
    }

    /** Every body treated so far. */
    public static List<Body> bodies() {
        return List.copyOf(BODIES);
    }

    /** A cell's body level (working out its body first), or Integer.MIN_VALUE. */
    static int levelOf(int ci, int ck) {
        return cell(ci, ck);
    }

    static boolean isLake(RegistryKey<Biome> key, float blue) {
        return kind(key, blue) == Kind.LAKE;
    }

    static void setTestHook(WaterTestHooks.Hook hook) {
        testHook = hook;
    }

    // forgets every level, claim and body, so a test can level the map again from scratch
    static void resetForTest() {
        for (int t = 0; t < TILES.length(); t++) TILES.set(t, null);
        CLAIMS.clear();
        BODIES.clear();
        LakeOutlets.resetForTest();
    }

    private static int cell(int ci, int ck) {
        int n = cells();
        if (ci < 0 || ck < 0 || ci >= n || ck >= n) return Integer.MIN_VALUE;
        short v = read(ci, ck);
        if (v == 0) {
            resolve(ci, ck);
            v = read(ci, ck);
        }
        return v == NONE || v == 0 ? Integer.MIN_VALUE : v - OFFSET;
    }

    private static int tileIndex(int ci, int ck) {
        return (ck / TILE) * TILES_ACROSS + ci / TILE;
    }

    private static short read(int ci, int ck) {
        short[] t = TILES.get(tileIndex(ci, ck));
        return t == null ? 0 : (short) SLOT.getAcquire(t, (ck % TILE) * TILE + ci % TILE);
    }

    private static void write(int ci, int ck, short v) {
        int index = tileIndex(ci, ck);
        short[] t = TILES.get(index);
        if (t == null) {
            TILES.compareAndSet(index, null, new short[TILE * TILE]);
            t = TILES.get(index);
        }
        SLOT.setRelease(t, (ck % TILE) * TILE + ci % TILE, v);
    }

    private static int cx(int ci) {
        return ci * CELL + CELL / 2;
    }

    private static MapBasedCustomBiome biomeAt(int ci, int ck) {
        return MiddleEarthHeightMap.getBiomeFromMap(cx(ci), cx(ck));
    }

    private static Kind kind(RegistryKey<Biome> key, float blue) {
        if (key == null || !MiddleEarthHeightMap.standingWater(key) || MiddleEarthHeightMap.springWater(key)) return null;
        if (key.getValue().getPath().contains("ocean")) return null;
        if (MiddleEarthHeightMap.wetland(key)) return Kind.WETLAND;
        return blue > 0 && !RiverChannels.isCode((int) blue) ? Kind.LAKE : null;
    }

    private static Kind kindAt(int ci, int ck) {
        int x = cx(ci), z = cx(ck);
        if (!MiddleEarthMapUtils.getInstance().isWorldCoordinateInBorder(x, z)) return null;
        return kind(biomeAt(ci, ck).getBiomeKey(), MiddleEarthHeightMap.riverBlue(x, z));
    }

    private static float ground(int ci, int ck) {
        return MiddleEarthChunkGenerator.DIRT_HEIGHT + ReliefLayer.height(cx(ci), cx(ck));
    }

    private static int target(int ci, int ck) {
        return biomeAt(ci, ck).getWaterHeight() + Math.round(ReliefLayer.waterLift(cx(ci), cx(ck)));
    }

    // levels the body holding a cell, or waits for the thread already levelling it; a failed body is released so a
    // later call can try it again
    private static void resolve(int ci, int ck) {
        Kind kind = kindAt(ci, ck);
        if (kind == null) {
            write(ci, ck, NONE);
            return;
        }
        Members body = walk(ci, ck, kind);
        CompletableFuture<Void> mine = new CompletableFuture<>();
        CompletableFuture<Void> owner = CLAIMS.putIfAbsent(body.key(), mine);
        WaterTestHooks.Hook hook = testHook;
        if (owner != null) {
            if (hook != null) hook.joining(body.key());
            owner.join();
            return;
        }
        try {
            if (hook != null) hook.levelling(body.key());
            level(body);
            mine.complete(null);
        } catch (RuntimeException | Error e) {
            mine.completeExceptionally(e);
            CLAIMS.remove(body.key(), mine);
            throw e;
        }
    }

    // the whole body is always walked, so a body too big to level is left alone however it is first reached
    private static Members walk(int ci, int ck, Kind kind) {
        int n = cells();
        Int2IntOpenHashMap index = new Int2IntOpenHashMap();
        index.defaultReturnValue(-1);
        IntArrayList members = new IntArrayList();
        int start = ck * n + ci, key = start;
        index.put(start, 0);
        members.add(start);
        boolean lifted = false;
        for (int head = 0; head < members.size(); head++) {
            int c = members.getInt(head), i = c % n, k = c / n;
            key = Math.min(key, c);
            if (!lifted && ReliefLayer.waterLift(cx(i), cx(k)) >= LIFTED) lifted = true;
            for (int d = 0; d < 4; d++) {
                int a = i + DI[d], b = k + DK[d];
                if (a < 0 || b < 0 || a >= n || b >= n) continue;
                int m = b * n + a;
                if (index.containsKey(m) || kindAt(a, b) != kind) continue;
                index.put(m, members.size());
                members.add(m);
            }
        }
        return new Members(kind, members, index, key, lifted);
    }

    // works out every cell's level, then publishes the outlets, the levels and the body record in that order
    private static void level(Members body) {
        int n = cells();
        IntArrayList members = body.cells();
        int size = members.size();
        boolean tooBig = size > MAX_CELLS;
        if (tooBig || !body.lifted()) {
            if (tooBig) LOGGER.warn("Standing water at cell {} {} spans over {} cells; it keeps its blended levels", body.key() % n, body.key() / n, MAX_CELLS);
            for (int j = 0; j < size; j++) write(members.getInt(j) % n, members.getInt(j) / n, NONE);
            return;
        }
        long started = System.nanoTime();
        int[] target = new int[size];
        float[] level = flood(body, target);
        int lowest = Integer.MAX_VALUE, highest = Integer.MIN_VALUE;
        for (float l : level) {
            lowest = Math.min(lowest, (int) Math.floor(l));
            highest = Math.max(highest, (int) Math.floor(l));
        }
        int ki = body.key() % n, kk = body.key() / n;
        String name = biomeAt(ki, kk).getBiomeKey().getValue().getPath();
        boolean lake = body.kind() == Kind.LAKE;
        if (lake) LakeOutlets.trace(name, cx(ki), cx(kk), lowest, members, body.index(), n);
        for (int j = 0; j < size; j++) write(members.getInt(j) % n, members.getInt(j) / n, (short) ((int) Math.floor(level[j]) + OFFSET));
        long ms = (System.nanoTime() - started) / 1_000_000;
        if (ms > SLOW_LEVEL_MS) LOGGER.info("Standing water at cell {} {} ({} cells) took {} ms to level", ki, kk, size, ms);
        BODIES.add(new Body(name, cx(ki), cx(kk), size, lake ? target[0] : mode(target), lowest, highest, !lake));
    }

    // fills target with each cell's own aim and returns the flooded levels: no cell above the lowest way out of it, and
    // a lake as one sheet at its lowest level
    private static float[] flood(Members body, int[] target) {
        int n = cells();
        IntArrayList members = body.cells();
        int size = members.size();
        float[] ground = new float[size];
        for (int j = 0; j < size; j++) {
            int c = members.getInt(j);
            target[j] = target(c % n, c / n);
            ground[j] = ground(c % n, c / n);
        }
        if (body.kind() == Kind.LAKE) Arrays.fill(target, mode(target));
        float[] level = new float[size];
        PriorityQueue<long[]> queue = new PriorityQueue<>((p, q) -> Float.compare(Float.intBitsToFloat((int) p[0]), Float.intBitsToFloat((int) q[0])));
        for (int j = 0; j < size; j++) {
            level[j] = rimLevel(body, members.getInt(j), target[j]);
            queue.add(new long[]{Float.floatToRawIntBits(level[j]), j});
        }
        boolean[] done = new boolean[size];
        while (!queue.isEmpty()) {
            long[] top = queue.poll();
            int j = (int) top[1];
            if (done[j] || Float.intBitsToFloat((int) top[0]) != level[j]) continue;
            done[j] = true;
            int c = members.getInt(j), i = c % n, k = c / n;
            float over = Math.max(ground[j], level[j]);
            for (int d = 0; d < 4; d++) {
                int a = i + DI[d], b = k + DK[d];
                int m = a < 0 || b < 0 || a >= n || b >= n ? -1 : body.index().get(b * n + a);
                if (m < 0 || done[m] || Math.min(target[m], over) >= level[m]) continue;
                level[m] = Math.min(target[m], over);
                queue.add(new long[]{Float.floatToRawIntBits(level[m]), m});
            }
        }
        if (body.kind() == Kind.LAKE) {
            float low = Float.MAX_VALUE;
            for (float l : level) low = Math.min(low, l);
            Arrays.fill(level, low);
        }
        return level;
    }

    // a cell's target, capped by how high water can stand beside it outside the body
    private static float rimLevel(Members body, int c, int target) {
        int n = cells(), i = c % n, k = c / n;
        float l = target;
        for (int d = 0; d < 4; d++) {
            int a = i + DI[d], b = k + DK[d];
            if (a < 0 || b < 0 || a >= n || b >= n || body.index().get(b * n + a) >= 0) continue;
            l = Math.min(l, outlet(body.kind(), a, b));
        }
        return l;
    }

    // how high water can stand next to a cell outside the body before it runs out there; +inf where it can't run out
    private static float outlet(Kind kind, int a, int b) {
        int x = cx(a), z = cx(b);
        if (!MiddleEarthMapUtils.getInstance().isWorldCoordinateInBorder(x, z)) return Float.POSITIVE_INFINITY;
        MapBasedCustomBiome biome = biomeAt(a, b);
        RegistryKey<Biome> key = biome.getBiomeKey();
        float blue = MiddleEarthHeightMap.riverBlue(x, z);
        boolean water = MiddleEarthHeightMap.standingWater(key) || blue > 0 || RiverChannels.isCode((int) blue);
        if (!water) return ground(a, b);
        if (kind == Kind.LAKE) return Float.POSITIVE_INFINITY;
        // a wetland drains into a graded river beside it; other water beside it sets nothing
        float graded = MiddleEarthHeightMap.bakedRiverLevel(key, x, z);
        return Float.isNaN(graded) ? Float.POSITIVE_INFINITY : Math.round(graded);
    }

    private static int mode(int[] values) {
        int[] sorted = values.clone();
        Arrays.sort(sorted);
        int best = sorted[0], bestRun = 0, run = 0;
        for (int j = 0; j < sorted.length; j++) {
            run = j > 0 && sorted[j] == sorted[j - 1] ? run + 1 : 1;
            if (run > bestRun) {
                bestRun = run;
                best = sorted[j];
            }
        }
        return best;
    }
}

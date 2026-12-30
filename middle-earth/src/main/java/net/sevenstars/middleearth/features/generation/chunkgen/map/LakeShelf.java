package net.sevenstars.middleearth.features.generation.chunkgen.map;

import net.minecraft.util.math.MathHelper;
import net.sevenstars.middleearth.features.generation.biomes.surface.LoreLakes;
import net.sevenstars.middleearth.features.generation.chunkgen.MiddleEarthChunkGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ConcurrentHashMap;

/**
 * The graded shore round a lore lake that asks for one in lore_lakes.json. Dry ground d blocks out from the water's edge
 * is held in a band over the water: flush at the edge, rising 1:4 to GENTLE_TO, 1:2 to STEEP_TO, and handed back to the
 * land over the rest of the shelf's reach. Ground over the band is cut and ground under it filled: flush to HOLD, then
 * allowed to fall 1:2, but never under the level its own paint would fill it to, so dry ground stays dry. Over the
 * whole shore box, dry ground beside water (the lake's, its outlet's or a river's) is held flush with it, so no step down
 * the outlet stands as a wall over lower ground.
 * <p>
 * Water is wherever the map's lake or river level stands over the ground before the shelf, whatever the paint, spread
 * into the shore by ShoreSpread as the chunk generator fills it: painted lake standing over the water is dry land and
 * graded like any other. Only columns that hold water are left as they are, so the lake and its outlet keep every
 * column of water they had.
 * <p>
 * Each lake's field, over its shore box, is built once per world seed on first use, from the map and the ground before the shelf
 * (never the finished heights, which are built on it), outside any lock, and published whole; a race builds the same
 * field twice and keeps one. Lookups never allocate.
 */
public final class LakeShelf {
    public static final float GENTLE_TO = 6, STEEP_TO = 24, HOLD = 4;
    private static final Logger LOGGER = LoggerFactory.getLogger("middle-earth/worldgen");
    private static final float MIN_BLEND = 1;
    private static final float DIAGONAL = (float) Math.sqrt(2);
    private static final int[] DX = {1, -1, 0, 0}, DZ = {0, 0, 1, -1};
    private static final ConcurrentHashMap<String, Field> FIELDS = new ConcurrentHashMap<>();

    // per column of a lake's shore box: distance to the nearest water (0 on it), that water's level, the column's own
    // water after the shore spread and the highest water directly beside it (Integer.MIN_VALUE for none)
    private record Field(long seed, float[] dist, int[] level, int[] water, int[] beside, int width) {
    }

    private LakeShelf() {
    }

    /** the shore's ground for a column, given its ground before the shelf: graded round its lake and held up beside its outlet */
    static float shape(int x, int z, float height) {
        LoreLakes.Lake lake = LoreLakes.shoreAt(x, z);
        if (lake == null) return height;
        Field f = field(lake);
        int i = index(lake, f, x, z);
        int own = Math.max(waterLevel(x, z), f.water[i]);
        if (holdsWater(own, height)) return height;
        float shaped = height;
        if (lake.holds(x, z)) {
            float d = f.dist[i] - 1, reach = lake.shore().shelf();
            if (d < reach && f.level[i] != Integer.MIN_VALUE) shaped = band(height, bank(f.level[i]), d, reach);
        }
        // dry ground stays dry: never cut under the level its own paint would fill it to
        if (own != Integer.MIN_VALUE) shaped = Math.max(shaped, Math.min(height, bank(own)));
        if (f.beside[i] != Integer.MIN_VALUE) shaped = Math.max(shaped, bank(f.beside[i]));
        return outletBank(x, z, shaped);
    }

    /**
     * Ground d blocks out from the water's edge, bank being the height flush with the water: cut to bank + rise(d),
     * filled to bank until HOLD and 1:2 under it after, and handed back to height between STEEP_TO and reach.
     */
    public static float band(float height, float bank, float d, float reach) {
        float hi = bank + rise(d), lo = bank - Math.max(0, d - HOLD) / 2;
        float shaped = MathHelper.clamp(height, lo, hi);
        float hand = MathHelper.clamp((reach - d) / Math.max(MIN_BLEND, reach - STEEP_TO), 0, 1);
        return height + hand * (shaped - height);
    }

    /** how far the shelf may stand over the water d blocks out from its edge */
    public static float rise(float d) {
        if (d < GENTLE_TO) return Math.max(0, d) / 4;
        return GENTLE_TO / 4 + (d - GENTLE_TO) / 2;
    }

    /**
     * Two-pass chamfer distance (blocks, diagonals at root 2) from every column whose level isn't Integer.MIN_VALUE, over
     * a w by h grid stored row by row in z; each other column takes the level of its nearest such column. Float.MAX_VALUE
     * where there is none.
     */
    public static float[] distances(int[] level, int w, int h) {
        float[] dist = new float[w * h];
        for (int i = 0; i < dist.length; i++) dist[i] = level[i] == Integer.MIN_VALUE ? Float.MAX_VALUE : 0;
        for (int k = 0; k < h; k++)
            for (int i = 0; i < w; i++) {
                relax(dist, level, w, h, k * w + i, i - 1, k, 1);
                relax(dist, level, w, h, k * w + i, i, k - 1, 1);
                relax(dist, level, w, h, k * w + i, i - 1, k - 1, DIAGONAL);
                relax(dist, level, w, h, k * w + i, i + 1, k - 1, DIAGONAL);
            }
        for (int k = h - 1; k >= 0; k--)
            for (int i = w - 1; i >= 0; i--) {
                relax(dist, level, w, h, k * w + i, i + 1, k, 1);
                relax(dist, level, w, h, k * w + i, i, k + 1, 1);
                relax(dist, level, w, h, k * w + i, i + 1, k + 1, DIAGONAL);
                relax(dist, level, w, h, k * w + i, i - 1, k + 1, DIAGONAL);
            }
        return dist;
    }

    /** whether water stands in a column over its ground before the shelf, the shore spread included */
    public static boolean waterBefore(int x, int z) {
        LoreLakes.Lake lake = LoreLakes.shoreAt(x, z);
        if (lake == null) return holdsWater(waterLevel(x, z), MiddleEarthHeightMap.shelfGround(x, z));
        Field f = field(lake);
        return f.water[index(lake, f, x, z)] != Integer.MIN_VALUE;
    }

    /** the water level the shelf grades a column against, or Integer.MIN_VALUE off any shelf */
    public static int shelfLevel(int x, int z) {
        LoreLakes.Lake lake = LoreLakes.shoreAt(x, z);
        if (lake == null || !lake.holds(x, z)) return Integer.MIN_VALUE;
        Field f = field(lake);
        return f.level[index(lake, f, x, z)];
    }

    private static int index(LoreLakes.Lake lake, Field f, int x, int z) {
        return (z - lake.shore().minZ()) * f.width + (x - lake.shore().minX());
    }

    // ground whose top block stands at the water's own top block, so water at that level can't spill over it; the column
    // writer takes heights whole, and half a block of margin keeps the truncation on the right side
    private static float bank(int level) {
        return level - MiddleEarthChunkGenerator.DIRT_HEIGHT + 0.5f;
    }

    // the level the map's lake or river water stands at in a column, as the world generator fills it
    private static int waterLevel(int x, int z) {
        return Math.max(MiddleEarthHeightMap.waterHeight(MiddleEarthHeightMap.getBiomeFromMap(x, z), x, z), MiddleEarthHeightMap.riverWaterY(x, z));
    }

    // water stands over ground whose top lies under its level, as the chunk generator fills it
    private static boolean holdsWater(int level, float height) {
        return MiddleEarthChunkGenerator.DIRT_HEIGHT + height < level;
    }

    // dry ground beside the outlet's walked water never lies under it, so no step stands as a wall over a hole
    private static float outletBank(int x, int z, float height) {
        float water = LakeOutlets.water(x, z);
        for (int d = 0; d < DX.length; d++) {
            float beside = LakeOutlets.water(x + DX[d], z + DZ[d]);
            if (!Float.isNaN(beside) && (Float.isNaN(water) || beside > water)) water = beside;
        }
        return Float.isNaN(water) ? height : Math.max(height, bank(Math.round(water)));
    }

    private static Field field(LoreLakes.Lake lake) {
        long seed = MiddleEarthHeightMap.getSeed();
        Field f = FIELDS.get(lake.name());
        if (f != null && f.seed == seed) return f;
        Field built = build(lake, seed);
        FIELDS.put(lake.name(), built);
        return built;
    }

    private static Field build(LoreLakes.Lake lake, long seed) {
        long start = System.nanoTime();
        LoreLakes.Shore box = lake.shore();
        int w = box.maxX() - box.minX() + 1, h = box.maxZ() - box.minZ() + 1;
        int[] water = spreadWater(box, w, h);
        int wet = 0;
        for (int v : water) if (v != Integer.MIN_VALUE) wet++;
        int[] beside = beside(water, w, h);
        int[] level = water.clone();
        float[] dist = distances(level, w, h);
        LOGGER.info("Shore shelf for {} built over {} columns, {} of them water, in {} ms (measured)", lake.name(), w * h, wet,
                (System.nanoTime() - start) / 1_000_000);
        return new Field(seed, dist, level, water, beside, w);
    }

    // each column's water over its ground before the shelf, spread as the generator spreads it; read over the box and
    // PASSES columns round it, so the spread reaches the box's own edge columns from outside it as it does in the world
    private static int[] spreadWater(LoreLakes.Shore box, int w, int h) {
        int pad = ShoreSpread.PASSES, pw = w + 2 * pad, ph = h + 2 * pad;
        int[] own = new int[pw * ph];
        float[] ground = new float[pw * ph];
        for (int k = 0; k < ph; k++)
            for (int i = 0; i < pw; i++) {
                int x = box.minX() - pad + i, z = box.minZ() - pad + k, at = k * pw + i, level = waterLevel(x, z);
                ground[at] = MiddleEarthChunkGenerator.DIRT_HEIGHT + MiddleEarthHeightMap.shelfGround(x, z);
                own[at] = ground[at] < level ? level : Integer.MIN_VALUE;
            }
        int[] spread = ShoreSpread.spread(own, ground, pw, ph, pad);
        int[] out = new int[w * h];
        for (int k = 0; k < h; k++) System.arraycopy(spread, (k + pad) * pw + pad, out, k * w, w);
        return out;
    }

    // for each dry column, the highest water level among its four neighbours; Integer.MIN_VALUE on water and off it
    private static int[] beside(int[] level, int w, int h) {
        int[] out = new int[w * h];
        for (int k = 0; k < h; k++)
            for (int i = 0; i < w; i++) {
                int at = k * w + i, best = Integer.MIN_VALUE;
                if (level[at] == Integer.MIN_VALUE)
                    for (int d = 0; d < DX.length; d++) {
                        int ni = i + DX[d], nk = k + DZ[d];
                        if (ni >= 0 && nk >= 0 && ni < w && nk < h) best = Math.max(best, level[nk * w + ni]);
                    }
                out[at] = best;
            }
        return out;
    }

    private static void relax(float[] dist, int[] level, int w, int h, int at, int i, int k, float step) {
        if (i < 0 || k < 0 || i >= w || k >= h) return;
        int from = k * w + i;
        if (dist[from] == Float.MAX_VALUE || dist[from] + step >= dist[at]) return;
        dist[at] = dist[from] + step;
        level[at] = level[from];
    }
}

package net.sevenstars.middleearth.features.water;

import it.unimi.dsi.fastutil.ints.Int2FloatOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayFIFOQueue;
import net.minecraft.registry.RegistryKey;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.biome.Biome;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME;
import net.sevenstars.middleearth.features.generation.biomes.surface.Coasts;
import net.sevenstars.middleearth.features.generation.biomes.surface.MapBasedBiomePool;
import net.sevenstars.middleearth.features.generation.biomes.surface.MapBasedCustomBiome;
import net.sevenstars.middleearth.features.generation.biomes.surface.RiverStyles;
import net.sevenstars.middleearth.features.generation.chunkgen.MiddleEarthChunkGenerator;
import net.sevenstars.middleearth.features.generation.chunkgen.map.LoreStreams;
import net.sevenstars.middleearth.features.generation.chunkgen.map.MiddleEarthHeightMap;
import net.sevenstars.middleearth.features.generation.map.MiddleEarthMapConfigs;
import net.sevenstars.middleearth.features.generation.map.MiddleEarthMapRuntime;
import net.sevenstars.middleearth.utils.resources.FileUtils;

import java.awt.image.BufferedImage;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Which way water moves in Middle-earth, for both the flowing texture and the push on swimmers and boats (vanilla reads
 * both from FluidState.getVelocity). Rivers run downstream at a strength set by their style and steepened by their fall;
 * the sea near a shore rolls in towards the land, which draws as waves washing up the beach.
 * Downstream comes from the painted map. Every river and lake pixel takes in the same rain and passes it to its neighbours
 * until it reaches the sea (a Poisson solve over the water network, sea held at 0); water runs down the resulting head.
 * Lore streams (LoreStreams) are drawn to the block and too narrow for the 4-block cells: each column of one runs down
 * its drawn course at a mountain stream's strength, steepened by its fall, read per column instead of from the cells.
 * Unlike a plain distance to the sea, this has no false divides where channels braid or loop: each branch of a loop
 * carries the flow from its upstream end to its downstream end, and the bigger river wins at a fork. Built once, off-thread.
 * Flow is worked out at the centre of each 4-block cell and read bilinearly between centres, so it ramps across cells and
 * across river, shore and still borders instead of stepping. Everything here reads the painted map and the height map,
 * never world chunks, so no read can load or generate a chunk; all caches are per thread.
 */
public final class RiverFlow {
    private static final int CELL_SHIFT = 2;
    private static final int CELL = 1 << CELL_SHIFT;
    private static final int CELL_CENTRE = CELL / 2;
    // a column that isn't sea but has at least this many of its four neighbours at sea counts as sea
    private static final int SEA_FILL = 3;
    private static final int CACHE = 1 << 12;
    private static final int SHORE_NODE = 2;
    private static final int[] SHORE_RADII = {2, 4, 6, 8};
    private static final float SHORE_PUSH = 0.35f;
    private static final float SLOPE_BOOST = 6;
    private static final float MAX_PUSH = 3;

    private static final Set<RegistryKey<Biome>> SEAS = Set.of(BiomeKeyRegistryME.OCEAN, BiomeKeyRegistryME.OCEAN_COAST,
            BiomeKeyRegistryME.FROZEN_OCEAN, BiomeKeyRegistryME.NURN_SEA, BiomeKeyRegistryME.SEA_OF_RHUN);

    private static volatile CompletableFuture<Int2FloatOpenHashMap> field;
    private static volatile int mapWidth;
    private static final float[] NOT_READY = new float[2];

    /** True while the renderer asks for vanilla flow only (the River flow lever off). */
    public static final ThreadLocal<Boolean> SKIP = ThreadLocal.withInitial(() -> false);

    /** Set each client tick: whether the player's world is Middle-earth, for views that carry no world (chunk meshes). */
    public static volatile boolean clientInMiddleEarth;

    private static final ThreadLocal<long[]> KEYS = ThreadLocal.withInitial(() -> {
        long[] k = new long[CACHE];
        java.util.Arrays.fill(k, Long.MIN_VALUE);
        return k;
    });
    private static final ThreadLocal<float[]> VALUES = ThreadLocal.withInitial(() -> new float[CACHE * 2]);
    private static final ThreadLocal<long[]> LAND_KEYS = ThreadLocal.withInitial(() -> {
        long[] k = new long[CACHE * 4];
        java.util.Arrays.fill(k, Long.MIN_VALUE);
        return k;
    });
    private static final ThreadLocal<boolean[]> LAND_VALUES = ThreadLocal.withInitial(() -> new boolean[CACHE * 4]);
    private static final ThreadLocal<long[]> SEA_KEYS = ThreadLocal.withInitial(() -> {
        long[] k = new long[CACHE * 4];
        java.util.Arrays.fill(k, Long.MIN_VALUE);
        return k;
    });
    private static final ThreadLocal<boolean[]> SEA_VALUES = ThreadLocal.withInitial(() -> new boolean[CACHE * 4]);
    // the four cell vectors round a column (x, z pairs), and a reading handed to callers that only want a result
    private static final ThreadLocal<float[]> CORNERS = ThreadLocal.withInitial(() -> new float[8]);
    private static final ThreadLocal<float[]> SCRATCH = ThreadLocal.withInitial(() -> new float[2]);
    // lore stream columns: direction (x, z) and push, NaN for a column on no stream
    private static final ThreadLocal<long[]> LORE_KEYS = ThreadLocal.withInitial(() -> {
        long[] k = new long[CACHE];
        java.util.Arrays.fill(k, Long.MIN_VALUE);
        return k;
    });
    private static final ThreadLocal<float[]> LORE_VALUES = ThreadLocal.withInitial(() -> new float[CACHE * 2]);
    private static final ThreadLocal<float[]> LORE_COURSE = ThreadLocal.withInitial(() -> new float[5]);

    private RiverFlow() {
    }

    /** The flow at a block column, x and z of a vector, or null where the water lies still. */
    public static float[] at(int x, int z) {
        float[] out = new float[2];
        return flow(x, z, out) ? out : null;
    }

    /** The flow at a block column written into out (x, z); false where the water lies still or the field isn't traced yet. */
    public static boolean flow(int x, int z, float[] out) {
        if (loreStream(x, z, out)) return true;
        int sx = x - CELL_CENTRE, sz = z - CELL_CENTRE;
        int cx = sx >> CELL_SHIFT, cz = sz >> CELL_SHIFT;
        float tx = (sx & (CELL - 1)) / (float) CELL, tz = (sz & (CELL - 1)) / (float) CELL;
        float[] c = CORNERS.get();
        if (!cell(cx, cz, c, 0) || !cell(cx + 1, cz, c, 2) || !cell(cx, cz + 1, c, 4) || !cell(cx + 1, cz + 1, c, 6)) return false;
        out[0] = FlowBlend.bilinear(c[0], c[2], c[4], c[6], tx, tz);
        out[1] = FlowBlend.bilinear(c[1], c[3], c[5], c[7], tx, tz);
        return out[0] != 0 || out[1] != 0;
    }

    /** The water's speed at a block column, or 0 where it lies still. */
    public static float speed(int x, int z) {
        float[] v = SCRATCH.get();
        return flow(x, z, v) ? (float) Math.hypot(v[0], v[1]) : 0;
    }

    /** A fluid velocity with this column's flow added; the same vector where the water lies still. */
    public static Vec3d withFlow(Vec3d velocity, int x, int z) {
        float[] v = SCRATCH.get();
        return flow(x, z, v) ? velocity.add(v[0], 0, v[1]) : velocity;
    }

    // a lore stream's column: down its course, at a mountain stream's push steepened by its fall
    private static boolean loreStream(int x, int z, float[] out) {
        long key = ((long) x << 32) | (z & 0xFFFFFFFFL);
        int slot = (int) ((key * 0x9E3779B97F4A7C15L) >>> 52) & (CACHE - 1);
        long[] keys = LORE_KEYS.get();
        float[] values = LORE_VALUES.get();
        if (keys[slot] != key) {
            float[] c = LORE_COURSE.get();
            keys[slot] = key;
            if (LoreStreams.course(x, z, c)) {
                float push = Math.min(MAX_PUSH, strength(BiomeKeyRegistryME.MOUNTAIN_STREAM) * (1 + SLOPE_BOOST * c[2]));
                values[slot * 2] = c[0] * push;
                values[slot * 2 + 1] = c[1] * push;
            } else {
                values[slot * 2] = Float.NaN;
            }
        }
        if (Float.isNaN(values[slot * 2])) return false;
        out[0] = values[slot * 2];
        out[1] = values[slot * 2 + 1];
        return true;
    }

    // one cell's vector, from the cache or worked out at its centre, into c at i; false while the field is being traced
    private static boolean cell(int cx, int cz, float[] c, int i) {
        long key = ((long) cx << 32) | (cz & 0xFFFFFFFFL);
        int slot = (int) ((key * 0x9E3779B97F4A7C15L) >>> 52) & (CACHE - 1);
        long[] keys = KEYS.get();
        float[] values = VALUES.get();
        if (keys[slot] != key) {
            float[] v = compute((cx << CELL_SHIFT) + CELL_CENTRE, (cz << CELL_SHIFT) + CELL_CENTRE);
            if (v == NOT_READY) return false; // don't remember a still cell while the river field is being traced
            keys[slot] = key;
            values[slot * 2] = v == null ? 0 : v[0];
            values[slot * 2 + 1] = v == null ? 0 : v[1];
        }
        c[i] = values[slot * 2];
        c[i + 1] = values[slot * 2 + 1];
        return true;
    }

    private static float[] compute(int x, int z) {
        MiddleEarthMapRuntime map;
        try {
            map = MiddleEarthMapRuntime.getInstance();
        } catch (RuntimeException e) {
            return null;
        }
        if (map == null) return null;
        MapBasedCustomBiome under = map.getBiome(x, z);
        if (under == null || under.getBiomeKey() == null) return null;
        RegistryKey<Biome> key = under.getBiomeKey();
        if (isRiver(key)) return river(map, x, z, key);
        if (Coasts.seaAt(map, x, z) != null || SEAS.contains(key)) return shore(x, z);
        return null;
    }

    // rivers

    public static boolean isRiver(RegistryKey<Biome> key) {
        return MapBasedBiomePool.riverbiomes.contains(key) || key == BiomeKeyRegistryME.MIRKWOOD_RIVER || key == BiomeKeyRegistryME.GREAT_RIVER
                || key == BiomeKeyRegistryME.MORGUL_RIVER || key == BiomeKeyRegistryME.RIVER_RUNNING || key == BiomeKeyRegistryME.NEN_HITHOEL_RAPIDS;
    }

    private static float[] river(MiddleEarthMapRuntime map, int x, int z, RegistryKey<Biome> painted) {
        Int2FloatOpenHashMap d = field();
        if (d == null) return NOT_READY;
        int scale = MiddleEarthMapConfigs.PIXEL_WEIGHT << MiddleEarthMapConfigs.MAP_ITERATION;
        // the head, sampled a painted pixel either side; water runs down it
        float here = distance(d, x, z, scale);
        if (Float.isNaN(here)) return null;
        float gx = slope(d, x, z, scale, scale, 0, here), gz = slope(d, x, z, scale, 0, scale, here);
        float len = (float) Math.sqrt(gx * gx + gz * gz);
        if (len < 1e-4f) return null;
        float push = strength(RiverStyles.styleAt(map, x, z, painted));
        if (MiddleEarthHeightMap.onRiverChannel(x, z))
            push = Math.min(MAX_PUSH, push * (1 + SLOPE_BOOST * MiddleEarthHeightMap.riverSlope(x, z)));
        return new float[]{-gx / len * push, -gz / len * push};
    }

    private static float slope(Int2FloatOpenHashMap d, int x, int z, int scale, int ox, int oz, float here) {
        float ahead = distance(d, x + ox, z + oz, scale), behind = distance(d, x - ox, z - oz, scale);
        if (Float.isNaN(ahead) && Float.isNaN(behind)) return 0;
        if (Float.isNaN(ahead)) return here - behind;
        if (Float.isNaN(behind)) return ahead - here;
        return (ahead - behind) / 2;
    }

    // bilinear over the river pixels around, NaN off the rivers
    private static float distance(Int2FloatOpenHashMap d, int x, int z, int scale) {
        float fx = (float) x / scale - 0.5f, fz = (float) z / scale - 0.5f;
        int px = (int) Math.floor(fx), pz = (int) Math.floor(fz);
        float ax = fx - px, az = fz - pz;
        float sum = 0, weight = 0;
        for (int k = 0; k < 4; k++) {
            int ix = px + (k & 1), iz = pz + (k >> 1);
            if (ix < 0 || iz < 0 || ix >= mapWidth) continue;
            float v = d.getOrDefault(iz * mapWidth + ix, -1f);
            if (v < 0) continue;
            float w = ((k & 1) == 1 ? ax : 1 - ax) * ((k >> 1) == 1 ? az : 1 - az);
            sum += w * v;
            weight += w;
        }
        return weight < 1e-3f ? Float.NaN : sum / weight;
    }

    // blocks a tick, in units of vanilla's flowing water
    private static float strength(RegistryKey<Biome> style) {
        if (style == BiomeKeyRegistryME.MOUNTAIN_STREAM || style == BiomeKeyRegistryME.NEN_HITHOEL_RAPIDS) return 1.6f;
        if (style == BiomeKeyRegistryME.COLD_RIVER) return 1.0f;
        if (style == BiomeKeyRegistryME.GREAT_RIVER) return 0.9f;
        if (style == BiomeKeyRegistryME.WOODLAND_RIVER || style == BiomeKeyRegistryME.MIRKWOOD_RIVER) return 0.8f;
        if (style == BiomeKeyRegistryME.MARSH_RIVER || style == BiomeKeyRegistryME.ETHIR_ANDUIN_RIVER_DELTA) return 0.35f;
        return 0.7f;
    }

    /** The head field (painted river pixel to head), waiting for it if it is still being built. For world generation. */
    public static Int2FloatOpenHashMap headNow() {
        field();
        return field.join();
    }

    /** Whether the head field is built; asking starts building it off-thread. */
    public static boolean ready() {
        return field() != null;
    }

    /** The painted map's width, once the head field is built. */
    public static int mapWidth() {
        return mapWidth;
    }

    /** Standing water a river can run into or out of: a sea, a lake or a pond. */
    public static boolean standing(RegistryKey<Biome> k) {
        if (k == null || isRiver(k)) return false;
        return SEAS.contains(k) || MapBasedBiomePool.waterBiomes.contains(k) || k == BiomeKeyRegistryME.NEN_HITHOEL;
    }

    private static Int2FloatOpenHashMap field() {
        CompletableFuture<Int2FloatOpenHashMap> f = field;
        if (f == null) {
            synchronized (RiverFlow.class) {
                if (field == null) field = CompletableFuture.supplyAsync(RiverFlow::build);
                f = field;
            }
        }
        return f.getNow(null);
    }

    private static Int2FloatOpenHashMap build() {
        BufferedImage image = FileUtils.getInstance().getResourceImage(MiddleEarthMapConfigs.INITIAL_IMAGE);
        Int2FloatOpenHashMap out = new Int2FloatOpenHashMap();
        if (image == null) return out;
        int w = image.getWidth(), h = image.getHeight();
        int[] rgb = image.getRGB(0, 0, w, h, null, 0, w);
        // 0 not water, 1 sea (a mouth), 2 river, 3 other standing water (lakes, ponds) a river may pass through
        byte[] kind = new byte[w * h];
        java.util.Map<Integer, Byte> byColour = new java.util.HashMap<>();
        for (int i = 0; i < rgb.length; i++) {
            kind[i] = byColour.computeIfAbsent(rgb[i] & 0xFFFFFF, c -> {
                MapBasedCustomBiome b;
                try {
                    b = MapBasedBiomePool.getBiomeByColor(c);
                } catch (RuntimeException e) {
                    return (byte) 0;
                }
                RegistryKey<Biome> k = b.getBiomeKey();
                if (k == null) return (byte) 0;
                if (SEAS.contains(k)) return (byte) 1;
                if (isRiver(k)) return (byte) 2;
                if (MapBasedBiomePool.waterBiomes.contains(k) || k == BiomeKeyRegistryME.NEN_HITHOEL) return (byte) 3;
                return (byte) 0;
            });
        }
        int[] dist = new int[w * h];
        java.util.Arrays.fill(dist, -1);
        IntArrayFIFOQueue queue = new IntArrayFIFOQueue();
        for (int i = 0; i < kind.length; i++) if (kind[i] == 1) { dist[i] = 0; queue.enqueue(i); }
        walk(queue, kind, dist, w, h);
        // inland waters with no way to the sea (Núrnen's own basin, closed lakes) drain into themselves
        for (int i = 0; i < kind.length; i++) if (kind[i] == 3 && dist[i] < 0) { dist[i] = 0; queue.enqueue(i); }
        walk(queue, kind, dist, w, h);
        double[] head = solveHead(kind, dist, w, h);
        for (int i = 0; i < kind.length; i++)
            if (kind[i] == 2 && dist[i] >= 0) out.put(i, (float) head[dist[i]]);
        mapWidth = w;
        MiddleEarth.LOGGER.logInfoMsg("River flow: %s river pixels traced to their mouths".formatted(out.size()));
        return out;
    }

    // Solves deg*h - sum(neighbour h) = 1 on every reached water pixel (sea neighbours count as 0, closed basins are
    // held at 0) by Jacobi-preconditioned conjugate gradients. Rewrites dist into each pixel's node index (-1 off it).
    private static double[] solveHead(byte[] kind, int[] dist, int w, int h) {
        int n = 0;
        it.unimi.dsi.fastutil.ints.IntArrayList pixels = new it.unimi.dsi.fastutil.ints.IntArrayList();
        it.unimi.dsi.fastutil.booleans.BooleanArrayList closed = new it.unimi.dsi.fastutil.booleans.BooleanArrayList();
        for (int i = 0; i < kind.length; i++) {
            if (kind[i] < 2 || dist[i] < 0) { dist[i] = -1; continue; }
            closed.add(kind[i] == 3 && dist[i] == 0);
            pixels.add(i);
            dist[i] = n++;
        }
        boolean[] held = closed.toBooleanArray();
        int[] nb = new int[n * 4];
        double[] deg = new double[n];
        for (int k = 0; k < n; k++) {
            int i = pixels.getInt(k), x = i % w, z = i / w;
            for (int d = 0; d < 4; d++) {
                int nx = x + (d == 0 ? 1 : d == 1 ? -1 : 0), nz = z + (d == 2 ? 1 : d == 3 ? -1 : 0);
                int j = nx < 0 || nz < 0 || nx >= w || nz >= h ? -1 : nz * w + nx;
                nb[k * 4 + d] = j < 0 ? -1 : dist[j];
                if (j >= 0 && (dist[j] >= 0 || kind[j] == 1)) deg[k]++;
            }
        }
        double[] x = new double[n], r = new double[n], zv = new double[n], p = new double[n], q = new double[n];
        double rz = 0, bb = 0;
        for (int k = 0; k < n; k++) {
            if (held[k] || deg[k] == 0) continue;
            r[k] = 1;
            zv[k] = 1 / deg[k];
            p[k] = zv[k];
            rz += r[k] * zv[k];
            bb += 1;
        }
        for (int it = 0; it < 60000 && rz > 0; it++) {
            double pq = 0;
            for (int k = 0; k < n; k++) {
                if (held[k] || deg[k] == 0) { q[k] = 0; continue; }
                double v = deg[k] * p[k];
                for (int d = 0; d < 4; d++) {
                    int j = nb[k * 4 + d];
                    if (j >= 0 && !held[j]) v -= p[j];
                }
                q[k] = v;
                pq += p[k] * v;
            }
            double a = rz / pq, rr = 0, rzNew = 0;
            for (int k = 0; k < n; k++) {
                x[k] += a * p[k];
                r[k] -= a * q[k];
                rr += r[k] * r[k];
                zv[k] = deg[k] == 0 ? 0 : r[k] / deg[k];
                rzNew += r[k] * zv[k];
            }
            if (rr < 1e-12 * bb) break;
            double beta = rzNew / rz;
            rz = rzNew;
            for (int k = 0; k < n; k++) p[k] = zv[k] + beta * p[k];
        }
        return x;
    }

    private static void walk(IntArrayFIFOQueue queue, byte[] kind, int[] dist, int w, int h) {
        while (!queue.isEmpty()) {
            int i = queue.dequeueInt();
            int x = i % w, z = i / w;
            for (int d = 0; d < 4; d++) {
                int nx = x + (d == 0 ? 1 : d == 1 ? -1 : 0), nz = z + (d == 2 ? 1 : d == 3 ? -1 : 0);
                if (nx < 0 || nz < 0 || nx >= w || nz >= h) continue;
                int n = nz * w + nx;
                if (dist[n] >= 0 || kind[n] < 2) continue;
                dist[n] = dist[i] + 1;
                queue.enqueue(n);
            }
        }
    }

    // shores

    // the sea a few blocks off a shore rolls towards the land around it; open water lies still
    private static float[] shore(int x, int z) {
        float sx = 0, sz = 0;
        int found = 0;
        for (int radius : SHORE_RADII) {
            for (int d = 0; d < 8; d++) {
                double a = d * Math.PI / 4;
                float ux = (float) Math.cos(a), uz = (float) Math.sin(a);
                if (land(x + Math.round(ux * radius), z + Math.round(uz * radius))) {
                    float w = 1f / radius;
                    sx += ux * w;
                    sz += uz * w;
                    found++;
                }
            }
            if (found > 0) break;
        }
        float len = (float) Math.sqrt(sx * sx + sz * sz);
        if (found == 0 || len < 1e-4f) return null;
        return new float[]{sx / len * SHORE_PUSH, sz / len * SHORE_PUSH};
    }

    /** Blocks from a sea column to the nearest land, up to the shore reach, or -1 farther out. */
    public static int shoreDistance(int x, int z) {
        for (int radius : SHORE_RADII) {
            for (int d = 0; d < 8; d++) {
                double a = d * Math.PI / 4;
                if (land(x + (int) Math.round(Math.cos(a) * radius), z + (int) Math.round(Math.sin(a) * radius))) return radius;
            }
        }
        return -1;
    }

    // shore waves (terrain.fsh draws them from the distance carried on each water vertex)

    public static final int WAVE_REACH = 16;
    /** Shore waves arrive this many times a day (24000 ticks): a whole number, so the shader's day wrap is seamless. */
    public static final int WAVES_PER_DAY = 170;
    private static final ThreadLocal<long[]> WAVE_KEYS = ThreadLocal.withInitial(() -> {
        long[] k = new long[CACHE];
        java.util.Arrays.fill(k, Long.MIN_VALUE);
        return k;
    });
    private static final ThreadLocal<float[]> WAVE_VALUES = ThreadLocal.withInitial(() -> new float[CACHE]);

    /** Whether a column's water belongs to a sea, where shore waves roll. */
    public static boolean seaWater(int x, int z) {
        if (paintedSea(x, z)) return true;
        // a one- or two-column pocket inside the sea is sea too, so the shore foam has no holes
        int around = (paintedSea(x + 1, z) ? 1 : 0) + (paintedSea(x - 1, z) ? 1 : 0) + (paintedSea(x, z + 1) ? 1 : 0) + (paintedSea(x, z - 1) ? 1 : 0);
        return around >= SEA_FILL;
    }

    /** How much of the 3x3 columns round this one are painted sea, 0 to 1, for blending sea looks across a coast. */
    public static float seaShare(int x, int z) {
        int n = 0;
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                if (paintedSea(x + dx, z + dz)) n++;
        return n / 9f;
    }

    // the painted map's sea at a column, kept per thread; nothing is kept while the map isn't loaded
    private static boolean paintedSea(int x, int z) {
        long key = ((long) x << 32) | (z & 0xFFFFFFFFL);
        int slot = (int) ((key * 0x9E3779B97F4A7C15L) >>> 50) & (CACHE * 4 - 1);
        long[] keys = SEA_KEYS.get();
        boolean[] values = SEA_VALUES.get();
        if (keys[slot] == key) return values[slot];
        MiddleEarthMapRuntime map;
        try {
            map = MiddleEarthMapRuntime.getInstance();
        } catch (RuntimeException e) {
            return false;
        }
        if (map == null) return false;
        MapBasedCustomBiome under = map.getBiome(x, z);
        boolean sea = (under != null && SEAS.contains(under.getBiomeKey())) || Coasts.seaAt(map, x, z) != null;
        keys[slot] = key;
        values[slot] = sea;
        return sea;
    }

    /** Blocks from a point on the sea to land, smooth between 2-block nodes, WAVE_REACH out on open water. */
    public static float shoreField(float x, float z) {
        float fx = x / SHORE_NODE, fz = z / SHORE_NODE;
        int nx = (int) Math.floor(fx), nz = (int) Math.floor(fz);
        float ax = fx - nx, az = fz - nz;
        float top = waveNode(nx, nz) * (1 - ax) + waveNode(nx + 1, nz) * ax;
        float bottom = waveNode(nx, nz + 1) * (1 - ax) + waveNode(nx + 1, nz + 1) * ax;
        return top * (1 - az) + bottom * az;
    }

    /** Where a wave is in its run in to the shore at a distance: crests pass where the fraction is 0 (see terrain.fsh). */
    public static float wavePhase(float x, float z, float distance, long time) {
        float day = (time % 24000L) / 24000f;
        float wobble = 0.06f * (float) Math.sin(x * 0.43 + z * 0.31) + 0.04f * (float) Math.sin(x * 0.17 - z * 0.53);
        float s = 4f * (float) Math.log(1 + distance / 12f) + day * WAVES_PER_DAY + wobble;
        return s - (float) Math.floor(s);
    }

    private static float waveNode(int nx, int nz) {
        long key = ((long) nx << 32) | (nz & 0xFFFFFFFFL);
        int slot = (int) ((key * 0x9E3779B97F4A7C15L) >>> 52) & (CACHE - 1);
        long[] keys = WAVE_KEYS.get();
        float[] values = WAVE_VALUES.get();
        if (keys[slot] == key) return values[slot];
        int x = nx * SHORE_NODE, z = nz * SHORE_NODE;
        float found = WAVE_REACH;
        if (land(x, z)) found = 0;
        else for (int r = 2; r < WAVE_REACH && found == WAVE_REACH; r += 2) {
            for (int d = 0; d < 16; d++) {
                double a = d * Math.PI / 8;
                if (land(x + (int) Math.round(Math.cos(a) * r), z + (int) Math.round(Math.sin(a) * r))) {
                    found = r - 1;
                    break;
                }
            }
        }
        keys[slot] = key;
        values[slot] = found;
        return found;
    }

    // ground above the sea's surface, on a 2-block lattice
    private static boolean land(int x, int z) {
        int nx = Math.floorDiv(x, SHORE_NODE), nz = Math.floorDiv(z, SHORE_NODE);
        long key = ((long) nx << 32) | (nz & 0xFFFFFFFFL);
        int slot = (int) ((key * 0x9E3779B97F4A7C15L) >>> 50) & (CACHE * 4 - 1);
        long[] keys = LAND_KEYS.get();
        boolean[] values = LAND_VALUES.get();
        if (keys[slot] != key) {
            keys[slot] = key;
            values[slot] = MiddleEarthChunkGenerator.DIRT_HEIGHT + MiddleEarthHeightMap.getHeight(nx * SHORE_NODE, nz * SHORE_NODE)
                    >= MiddleEarthChunkGenerator.WATER_HEIGHT;
        }
        return values[slot];
    }
}

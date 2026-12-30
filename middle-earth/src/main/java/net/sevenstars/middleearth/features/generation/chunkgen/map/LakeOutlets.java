package net.sevenstars.middleearth.features.generation.chunkgen.map;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2FloatMap;
import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.registry.RegistryKey;
import net.minecraft.world.biome.Biome;
import net.sevenstars.middleearth.features.generation.biomes.surface.LoreLakes;
import net.sevenstars.middleearth.features.generation.chunkgen.MiddleEarthChunkGenerator;
import net.sevenstars.middleearth.features.generation.map.MiddleEarthMapConfigs;
import net.sevenstars.middleearth.features.generation.map.MiddleEarthMapUtils;
import net.sevenstars.middleearth.features.generation.map.RiverChannels;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicIntegerArray;
import java.util.concurrent.atomic.AtomicReferenceArray;

/**
 * Where a lifted lake spills out. A lake fills its basin and leaves by the painted river at its rim, so the river
 * starts at the lake's own level and falls from there, in steps of at most FALL_STEP (or the lake's own, from
 * lore_lakes.json), until it meets the river bake.
 * Each lake's channels are walked once, when the lake is levelled, on a NODE-block lattice and from map data only (the
 * paint, the relief and the bake), so the result never depends on what was generated first. Every lattice node at the
 * same distance from the lake gets the same water, so a wide river never steps across its width. The painted margin
 * round the shore starts at the lake's level and is walked across any rim of higher ground (which is cut down to the
 * water); beyond it the walk never climbs a side stream above its water, and it hands over to the bake only once it has
 * come down to it.
 * <p>
 * The walked water is kept in fixed 512-block regions, each an immutable primitive map swapped in whole by
 * compare-and-set, so a lake publishes only the regions it touches and a lookup never boxes or locks.
 */
public final class LakeOutlets {
    public static final int NODE = 4;
    public static final float FALL_STEP = 2;
    // how far a traced channel's bed lies under its water, and how far over the water the walk may go on rising ground
    static final float DEPTH = 3;
    // half a block either way still counts as the same level (an inflow's bake, a join with the bake, a higher rim)
    private static final float JOIN_SLACK = 0.5f;
    private static final int MAX_LAYERS = 48;
    // steps from the shore that belong to the lake's painted margin rather than to a river
    private static final int RIM_STEPS = 3;
    // any lake whose walk could reach a column lies within this many cells of it
    private static final int REACH = (MAX_LAYERS * NODE + 2 * StandingWater.CELL) / StandingWater.CELL + 1;
    // a node is stored in every region within this many blocks, more than a lookup's farthest node
    private static final int NODE_REACH = 2 * NODE;
    private static final int REGION = 16 * StandingWater.CELL;
    private static final int REGIONS_ACROSS = (MiddleEarthMapConfigs.FULL_MAP_SIZE + REGION - 1) / REGION;
    private static final AtomicReferenceArray<Long2FloatOpenHashMap> REGIONS = new AtomicReferenceArray<>(REGIONS_ACROSS * REGIONS_ACROSS);
    private static final int TILE = 64;
    private static final int TILES_ACROSS = (StandingWater.cells() + TILE - 1) / TILE;
    // set only once every lake in reach is levelled, so a thread that sees it also sees their traces
    private static final AtomicReferenceArray<AtomicIntegerArray> RESOLVED = new AtomicReferenceArray<>(TILES_ACROSS * TILES_ACROSS);
    private static final ConcurrentLinkedQueue<Outlet> OUTLETS = new ConcurrentLinkedQueue<>();
    private static final int[] DI = {1, -1, 0, 0}, DK = {0, 0, 1, -1};

    /** One walked channel, for the water survey: its water by distance from the lake, and a node of each step. */
    public record Outlet(String lake, int lakeX, int lakeZ, int level, int mouthX, int mouthZ, float[] water, long[][] nodes, boolean joined, boolean capped) {
        public boolean spills() {
            return water.length > 0 && water[water.length - 1] < level - JOIN_SLACK;
        }
    }

    // one walk in progress: the river's current water, the nodes already reached and the water given to each
    private static final class Walk {
        final LongOpenHashSet seen;
        final Long2FloatOpenHashMap water;
        final float fall;
        float running;
        boolean joined;

        Walk(LongArrayList mouth, Long2FloatOpenHashMap water, float level, float fall) {
            this.seen = new LongOpenHashSet(mouth);
            this.water = water;
            this.running = level;
            this.fall = fall;
        }
    }

    private LakeOutlets() {
    }

    public static List<Outlet> outlets() {
        return List.copyOf(OUTLETS);
    }

    public static int nodeX(long node) {
        return (int) (node >> 32) * NODE;
    }

    public static int nodeZ(long node) {
        return (int) node * NODE;
    }

    /** The traced water at one lattice node, NaN off every trace. */
    public static float nodeWater(long node) {
        Long2FloatOpenHashMap region = region(nodeX(node), nodeZ(node));
        return region == null ? Float.NaN : region.get(node);
    }

    static void resetForTest() {
        for (int r = 0; r < REGIONS.length(); r++) REGIONS.set(r, null);
        for (int t = 0; t < RESOLVED.length(); t++) RESOLVED.set(t, null);
        OUTLETS.clear();
    }

    private static long node(int gx, int gz) {
        return (long) gx << 32 | (gz & 0xFFFFFFFFL);
    }

    private static int regionIndex(int x, int z) {
        int rx = Math.floorDiv(x, REGION), rz = Math.floorDiv(z, REGION);
        return rx < 0 || rz < 0 || rx >= REGIONS_ACROSS || rz >= REGIONS_ACROSS ? -1 : rz * REGIONS_ACROSS + rx;
    }

    private static Long2FloatOpenHashMap region(int x, int z) {
        int r = regionIndex(x, z);
        return r < 0 ? null : REGIONS.get(r);
    }

    /**
     * The traced outlet water at a column (from the nearest traced node within a node and a half), or NaN. Every lake
     * that could reach the column is levelled first, so the answer is the same whatever was generated before.
     */
    static float water(int x, int z) {
        resolve(Math.floorDiv(x, StandingWater.CELL), Math.floorDiv(z, StandingWater.CELL));
        Long2FloatOpenHashMap region = region(x, z);
        if (region == null) return Float.NaN;
        int gx = Math.floorDiv(x + NODE / 2, NODE), gz = Math.floorDiv(z + NODE / 2, NODE);
        float best = Float.NaN;
        int bestD = Integer.MAX_VALUE;
        for (int o = 0; o < 9; o++) {
            int ax = gx + o % 3 - 1, az = gz + o / 3 - 1;
            float w = region.get(node(ax, az));
            if (Float.isNaN(w)) continue;
            int ex = ax * NODE - x, ez = az * NODE - z, d = ex * ex + ez * ez;
            if (d < bestD || d == bestD && w < best) {
                bestD = d;
                best = w;
            }
        }
        return best;
    }

    private static void resolve(int ci, int ck) {
        int n = StandingWater.cells();
        if (ci < 0 || ck < 0 || ci >= n || ck >= n) return;
        int index = (ck / TILE) * TILES_ACROSS + ci / TILE;
        AtomicIntegerArray tile = RESOLVED.get(index);
        if (tile == null) {
            RESOLVED.compareAndSet(index, null, new AtomicIntegerArray(TILE * TILE));
            tile = RESOLVED.get(index);
        }
        int slot = (ck % TILE) * TILE + ci % TILE;
        if (tile.get(slot) != 0) return;
        for (int dk = -REACH; dk <= REACH; dk++)
            for (int di = -REACH; di <= REACH; di++) StandingWater.levelOf(ci + di, ck + dk);
        tile.set(slot, 1);
    }

    // a column of the lake itself: painted water in a lake biome
    private static boolean lake(int x, int z) {
        if (!MiddleEarthMapUtils.getInstance().isWorldCoordinateInBorder(x, z)) return false;
        return StandingWater.isLake(MiddleEarthHeightMap.getBiomeFromMap(x, z).getBiomeKey(), MiddleEarthHeightMap.riverBlue(x, z));
    }

    // a column of a painted river (not a carved channel, which grades itself, and not other standing water)
    private static boolean channel(int x, int z) {
        if (!MiddleEarthMapUtils.getInstance().isWorldCoordinateInBorder(x, z)) return false;
        float blue = MiddleEarthHeightMap.riverBlue(x, z);
        if (blue < MiddleEarthHeightMap.BANK_BLUE || RiverChannels.isCode((int) blue)) return false;
        RegistryKey<Biome> key = MiddleEarthHeightMap.getBiomeFromMap(x, z).getBiomeKey();
        return !MiddleEarthHeightMap.standingWater(key);
    }

    // where a painted river's water would lie of itself: the valley floor less a block, from the relief alone
    private static float floor(int x, int z) {
        return MiddleEarthChunkGenerator.DIRT_HEIGHT + MiddleEarthHeightMap.valleyFloor(x, z);
    }

    private static float baked(int x, int z) {
        float s = ReliefLayer.riverSurface(x, z);
        return Float.isNaN(s) ? s : s + MiddleEarthChunkGenerator.DIRT_HEIGHT;
    }

    /**
     * Walks every painted river leaving one levelled lake and publishes the water found. Called while the lake is being
     * levelled, before its cells are written, and reads map data only.
     */
    static void trace(String lakeName, int lakeX, int lakeZ, int level, IntArrayList members, Int2IntOpenHashMap index, int n) {
        LongOpenHashSet left = mouthSeeds(members, index, n);
        Long2FloatOpenHashMap water = new Long2FloatOpenHashMap();
        water.defaultReturnValue(Float.NaN);
        List<Outlet> found = new ArrayList<>();
        // one walk per channel mouth: seeds that touch each other belong to the same river
        while (!left.isEmpty()) {
            Outlet outlet = walk(lakeName, lakeX, lakeZ, level, mouth(left), water);
            if (outlet != null) found.add(outlet);
        }
        publish(water);
        OUTLETS.addAll(found);
    }

    // the channel nodes beside the lake's own water, scanned round its edge cells
    private static LongOpenHashSet mouthSeeds(IntArrayList members, Int2IntOpenHashMap index, int n) {
        LongOpenHashSet scanned = new LongOpenHashSet(), seeds = new LongOpenHashSet();
        for (int j = 0; j < members.size(); j++) {
            int c = members.getInt(j), i = c % n, k = c / n;
            if (!edge(i, k, index, n)) continue;
            for (int o = 0; o < 9; o++) {
                int a = i + o % 3 - 1, b = k + o / 3 - 1;
                boolean inside = a >= 0 && b >= 0 && a < n && b < n;
                if (inside && (o == 4 || index.get(b * n + a) < 0) && scanned.add(node(a, b))) scanCell(a, b, seeds);
            }
        }
        return seeds;
    }

    private static boolean edge(int i, int k, Int2IntOpenHashMap index, int n) {
        for (int o = 0; o < 9; o++) {
            int a = i + o % 3 - 1, b = k + o / 3 - 1;
            if (a < 0 || b < 0 || a >= n || b >= n || index.get(b * n + a) < 0) return true;
        }
        return false;
    }

    // adds every channel node of a cell that sits beside a lake node
    private static void scanCell(int a, int b, LongOpenHashSet seeds) {
        int per = StandingWater.CELL / NODE;
        for (int g = 0; g < per * per; g++) {
            int gx = a * per + g % per, gz = b * per + g / per;
            if (!lake(gx * NODE, gz * NODE)) continue;
            for (int d = 0; d < 4; d++)
                if (channel((gx + DI[d]) * NODE, (gz + DK[d]) * NODE)) seeds.add(node(gx + DI[d], gz + DK[d]));
        }
    }

    // takes one mouth out of the seeds left: a seed and every seed joined to it
    private static LongArrayList mouth(LongOpenHashSet left) {
        long first = left.iterator().nextLong();
        LongArrayList mouth = new LongArrayList();
        mouth.add(first);
        left.remove(first);
        for (int h = 0; h < mouth.size(); h++) {
            long s = mouth.getLong(h);
            int sx = (int) (s >> 32), sz = (int) s;
            for (int o = 0; o < 9; o++) {
                long m = node(sx + o % 3 - 1, sz + o / 3 - 1);
                if (left.remove(m)) mouth.add(m);
            }
        }
        return mouth;
    }

    private static Outlet walk(String lakeName, int lakeX, int lakeZ, int level, LongArrayList mouth, Long2FloatOpenHashMap water) {
        Walk walk = new Walk(mouth, water, level, LoreLakes.fallStep(lakeX, lakeZ, FALL_STEP));
        // a river coming down into the lake keeps its own bake; anything else at the shore stands at the lake's level,
        // cut through whatever rim the relief raises there
        LongArrayList layer = new LongArrayList();
        for (long s : mouth) {
            float b = baked(nodeX(s), nodeZ(s));
            if (Float.isNaN(b) || b <= level + JOIN_SLACK) layer.add(s);
        }
        List<Float> steps = new ArrayList<>();
        List<long[]> nodes = new ArrayList<>();
        while (!layer.isEmpty() && steps.size() < MAX_LAYERS) {
            float step = steps.isEmpty() ? walk.running : stepLevel(layer, walk);
            LongArrayList kept = handOver(layer, step, walk);
            if (kept.isEmpty()) break;
            steps.add(step);
            nodes.add(kept.toLongArray());
            walk.running = step;
            layer = nextLayer(kept, walk, steps.size());
        }
        if (steps.isEmpty()) return null;
        float[] w = new float[steps.size()];
        for (int i = 0; i < w.length; i++) w[i] = steps.get(i);
        return new Outlet(lakeName, lakeX, lakeZ, level, nodeX(mouth.getLong(0)), nodeZ(mouth.getLong(0)), w, nodes.toArray(new long[0][]), walk.joined, !layer.isEmpty());
    }

    // the whole step stands at one level: the lowest any of its nodes would fall to
    private static float stepLevel(LongArrayList layer, Walk walk) {
        float running = walk.running, step = Float.MAX_VALUE;
        for (long m : layer) {
            int x = nodeX(m), z = nodeZ(m);
            float own = Math.max(running - walk.fall, floor(x, z));
            float b = baked(x, z);
            if (!Float.isNaN(b)) own = Math.max(own, b);
            step = Math.min(step, Math.min(running, own));
        }
        return step;
    }

    // drops the nodes where the river has come down to a bake no higher than the river above it: the bake carries on there
    private static LongArrayList handOver(LongArrayList layer, float step, Walk walk) {
        LongArrayList kept = new LongArrayList();
        for (long m : layer) {
            float b = baked(nodeX(m), nodeZ(m));
            if (!Float.isNaN(b) && step <= b + JOIN_SLACK && b <= walk.running + JOIN_SLACK) walk.joined = true;
            else kept.add(m);
        }
        return kept;
    }

    // gives the kept nodes their water and finds the next ring of channel nodes the river can reach
    private static LongArrayList nextLayer(LongArrayList kept, Walk walk, int steps) {
        LongArrayList next = new LongArrayList();
        for (long m : kept) {
            float had = walk.water.get(m);
            if (Float.isNaN(had) || walk.running < had) walk.water.put(m, walk.running);
            int gx = (int) (m >> 32), gz = (int) m;
            for (int d = 0; d < 4; d++) {
                long a = node(gx + DI[d], gz + DK[d]);
                if (!walk.seen.contains(a) && reaches(gx + DI[d], gz + DK[d], walk.running, steps)) {
                    walk.seen.add(a);
                    next.add(a);
                }
            }
        }
        return next;
    }

    // the painted margin round the lake is crossed whatever the ground does (only a river baked higher stops it); further
    // out the walk never goes up a side stream whose bed rises over the water
    private static boolean reaches(int gx, int gz, float running, int steps) {
        int x = gx * NODE, z = gz * NODE;
        if (!channel(x, z)) return false;
        if (steps > RIM_STEPS) return floor(x, z) <= running + DEPTH;
        float b = baked(x, z);
        return Float.isNaN(b) || b <= running + JOIN_SLACK;
    }

    // merges one lake's water into every region within reach of each node, keeping the lower water where lakes meet
    private static void publish(Long2FloatOpenHashMap water) {
        Int2ObjectOpenHashMap<Long2FloatOpenHashMap> byRegion = new Int2ObjectOpenHashMap<>();
        for (Long2FloatMap.Entry e : water.long2FloatEntrySet()) {
            int x = nodeX(e.getLongKey()), z = nodeZ(e.getLongKey());
            for (int o = 0; o < 4; o++) {
                int r = regionIndex(x + (o % 2 == 0 ? -NODE_REACH : NODE_REACH), z + (o < 2 ? -NODE_REACH : NODE_REACH));
                if (r < 0) continue;
                Long2FloatOpenHashMap part = byRegion.get(r);
                if (part == null) byRegion.put(r, part = new Long2FloatOpenHashMap());
                part.put(e.getLongKey(), e.getFloatValue());
            }
        }
        for (Int2ObjectMap.Entry<Long2FloatOpenHashMap> e : byRegion.int2ObjectEntrySet()) merge(e.getIntKey(), e.getValue());
    }

    private static void merge(int r, Long2FloatOpenHashMap add) {
        while (true) {
            Long2FloatOpenHashMap old = REGIONS.get(r);
            Long2FloatOpenHashMap copy = old == null ? new Long2FloatOpenHashMap(add.size()) : new Long2FloatOpenHashMap(old);
            copy.defaultReturnValue(Float.NaN);
            for (Long2FloatMap.Entry e : add.long2FloatEntrySet()) {
                float had = copy.get(e.getLongKey());
                if (Float.isNaN(had) || e.getFloatValue() < had) copy.put(e.getLongKey(), e.getFloatValue());
            }
            if (REGIONS.compareAndSet(r, old, copy)) return;
        }
    }
}

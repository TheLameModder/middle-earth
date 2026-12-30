package net.sevenstars.middleearth.features.generation.chunkgen.map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.util.math.MathHelper;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.generation.chunkgen.MiddleEarthChunkGenerator;
import net.sevenstars.middleearth.features.generation.map.MiddleEarthMapConfigs;

import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

// Lore streams: small named streams drawn to the block, too narrow for the river channels' 4-block pixels (which also
// taper a course to a point at its source). Each comes from relief/lore_streams.json beside relief.u16: a line of
// {x, z, water top y} points from source to mouth. The water is two blocks across and one deep unless the stream's
// "water" sets half_width and depth (a river leaving a mountain); with end_half_width and widen_over the water widens
// evenly to end_half_width over that many blocks before the mouth. The offset from the line is measured along the minor
// axis of the line's direction, so each step along the major axis holds the same columns, diagonals included.
// A stream may leave a cave: the line runs `depth` blocks back into the rock past its first point, and the tunnel goes on
// down the course while rock stands more than a roof over the water; there the water runs under an arched roof. Inside
// the tunnel the drawn water heights are kept, and where the hill over it is too low it is raised, filling back into the
// slope behind so no trough is left between the two.
// Past the tunnel the drawn heights only set where the water starts: once per world the open course is graded against
// the real ground, a block under the lowest ground across the channel and never rising downstream, so the water sits in
// the land instead of on a raised bank, and steep ground gives falls. Where the course reaches a lake or river the
// stream ends at that water's level and leaves its bed alone.
// A stream with "banks": {"reach": n} gets eased banks instead of the raised ones: the ground beside its water is cut
// as well as filled, held flush for a strip by the water, then let rise no steeper than 1:4, 1:2 and 1:1 out to n
// blocks, handing back to the hillside over the last few; past the tunnel's mouth the cutting comes in gradually, so
// the rock round the mouth stands.
public final class LoreStreams {
    public static final int NONE = 0, AIR = 1, WATER = 2;

    private static final float HALF = 1; // default half width of the water, along the minor axis
    private static final float BANK = 2; // blocks of bank beyond the water held at least a block over it
    private static final float FADE = 4; // blocks over which a raised bank eases back to the ground
    private static final float CAVE_RUN = 48; // how far down the course the tunnel may run on under standing rock
    private static final int CRUST = 2; // rock kept over the arch
    private static final int QUIET = 4; // other caves keep this far off a stream's tunnel
    private static final float BACK = 24; // how far behind the tunnel's end a raised hill is held level into the slope
    private static final float RAISE_REACH = 16; // a raised hill falls 1:1 to the ground within this many blocks
    private static final float SLOPE_SPAN = 4; // blocks either side over which a course's fall is read
    // eased banks, in blocks out from the water's edge: flush to SHELF, 1:4 to GENTLE_TO, 1:2 to STEEP_TO, 1:1 beyond;
    // low ground is filled flush to HOLD and may fall 1:2 past it
    public static final float SHELF = 2, GENTLE_TO = 6, STEEP_TO = 14, HOLD = 4;
    private static final float EASE_FADE = 8; // blocks at the end of the reach over which the shaping hands back
    private static final float MOUTH_EASE = 12; // blocks past the tunnel's mouth over which the cutting comes in
    private static final float BESIDE = 2; // blocks out from the water's edge a bank may have open water beside it

    private record Stream(int id, float[][] pts, float[] start, float[][] dir, float[] len, float length, float half, float halfEnd,
                          float widen, int depth,
                          float caveDepth, float caveHalf, float caveRoof,
                          int minX, int maxX, int minZ, int maxZ,
                          int caveMinX, int caveMaxX, int caveMinZ, int caveMaxZ, int caveMinY, int caveMaxY, float ease) {
    }

    // one world's graded courses: where each tunnel opens (blocks along) and the water top at each whole block along
    private record Graded(long seed, float[] mouth, float[][] level) {
    }

    private static final List<String> NAMES = new ArrayList<>(); // filled by load(), so declared before it runs
    private static final List<Stream> STREAMS = load();
    private static volatile Graded graded;

    private LoreStreams() {
    }

    public static boolean nearChunk(int startX, int startZ) {
        for (Stream s : STREAMS)
            if (s.caveDepth > 0 && startX + 15 >= s.caveMinX - QUIET && startX <= s.caveMaxX + QUIET && startZ + 15 >= s.caveMinZ - QUIET && startZ <= s.caveMaxZ + QUIET)
                return true;
        return false;
    }

    // worked out once per world seed and shared by every worldgen thread; grading reads only the ground below the
    // streams' own carve, so it never comes back here
    private static Graded graded() {
        long seed = MiddleEarthHeightMap.getSeed();
        Graded g = graded;
        if (g != null && g.seed == seed) return g;
        synchronized (LoreStreams.class) {
            g = graded;
            if (g == null || g.seed != seed) {
                g = grade(seed);
                graded = g;
            }
            return g;
        }
    }

    private static Graded grade(long seed) {
        float[] mouth = new float[STREAMS.size()];
        float[][] level = new float[STREAMS.size()][];
        for (Stream s : STREAMS) {
            int n = (int) Math.ceil(s.length) + 1;
            float[] lv = new float[n];
            // the tunnel runs on while the ground over the course stands clear of its roof
            int open = 0;
            if (s.caveDepth > 0) {
                while (open < n && open <= CAVE_RUN) {
                    float[] p = pointAt(s, open);
                    if (groundTop(Math.round(p[0]), Math.round(p[1])) <= Math.round(p[2]) + s.caveRoof + CRUST) break;
                    open++;
                }
            }
            float water = pointAt(s, open)[2];
            for (int a = 0; a < n; a++) {
                float[] p = pointAt(s, a);
                if (a < open) {
                    lv[a] = p[2];
                    continue;
                }
                water = Math.min(water, (float) Math.floor(lowestAcross(s, p, a) + 0.5f) - 1);
                lv[a] = water;
            }
            int into = receiving(s);
            if (into != Integer.MIN_VALUE && s.ease > 0) meetLevel(s, lv, open, into);
            // never under the lake or river it runs into while the ground holds it; where the shore drops below that
            // water before the lake's own edge, the stream follows the ground down instead of standing on raised banks
            else if (into != Integer.MIN_VALUE) for (int a = open; a < n; a++) {
                float[] p = pointAt(s, a);
                if (inReceivingWater(Math.round(p[0]), Math.round(p[1]))) break;
                if ((float) Math.floor(lowestAcross(s, p, a) + 0.5f) - 1 < into) break;
                lv[a] = Math.max(lv[a], into);
            }
            mouth[s.id] = open;
            level[s.id] = lv;
        }
        return new Graded(seed, mouth, level);
    }

    // an eased stream comes down to the water it runs into and no lower: its top block never under that water's, and level
    // with it from the water's edge on, so the shore beside its course under the lake is graded flush, never cut below
    private static void meetLevel(Stream s, float[] lv, int open, int into) {
        boolean reached = false;
        for (int a = open; a < lv.length; a++) {
            float[] p = pointAt(s, a);
            reached |= inReceivingWater(Math.round(p[0]), Math.round(p[1]));
            lv[a] = reached ? into + 1 : Math.max(lv[a], into + 1);
        }
    }

    // {x, z, drawn water top} at a distance along the course; behind the first point it runs on back along the first leg
    private static float[] pointAt(Stream s, float along) {
        int i = 0;
        while (i < s.len.length - 1 && along > s.start[i + 1]) i++;
        float d = along - s.start[i];
        float t = MathHelper.clamp(d / s.len[i], 0f, 1f);
        return new float[]{s.pts[i][0] + s.dir[i][0] * d, s.pts[i][1] + s.dir[i][1] * d,
                s.pts[i][2] + (s.pts[i + 1][2] - s.pts[i][2]) * t};
    }

    // the water's half width at a distance along: the drawn width, widening evenly over the last `widen` blocks
    private static float halfAt(Stream s, float along) {
        if (s.widen <= 0) return s.half;
        float t = MathHelper.clamp((along - (s.length - s.widen)) / s.widen, 0f, 1f);
        return s.half + (s.halfEnd - s.half) * t;
    }

    private static float widest(Stream s) {
        return Math.max(s.half, s.halfEnd);
    }

    // the top of the ground at a column, before the streams' own carve
    private static float groundTop(int x, int z) {
        return MiddleEarthChunkGenerator.DIRT_HEIGHT + MiddleEarthHeightMap.getStreamGround(x, z);
    }

    // the lowest ground top across the channel and a block either side of it; an eased stream leaves out the water it runs
    // into, whose bed is no bank
    private static float lowestAcross(Stream s, float[] p, float along) {
        int i = 0;
        // the leg this point lies on, for the direction across it
        for (int k = 0; k < s.len.length; k++) {
            float ux = s.dir[k][0], uz = s.dir[k][1];
            float t = (p[0] - s.pts[k][0]) * ux + (p[1] - s.pts[k][1]) * uz;
            if (t >= -0.01f && t <= s.len[k] + 0.01f) {
                i = k;
                break;
            }
        }
        float nx = -s.dir[i][1], nz = s.dir[i][0];
        float low = Float.MAX_VALUE, half = halfAt(s, along);
        for (float off = -half - 1; off <= half + 1; off += 1) {
            int x = Math.round(p[0] + nx * off), z = Math.round(p[1] + nz * off);
            if (s.ease > 0 && inReceivingWater(x, z)) continue;
            low = Math.min(low, groundTop(x, z));
        }
        return low;
    }

    // the level of the lake or river at the course's end, or Integer.MIN_VALUE where it runs into none
    private static int receiving(Stream s) {
        int best = Integer.MIN_VALUE;
        float[] end = pointAt(s, s.length);
        float[] d = s.dir[s.dir.length - 1];
        for (int step = -2; step <= 6; step++) {
            best = Math.max(best, receivingAt(Math.round(end[0] + d[0] * step), Math.round(end[1] + d[1] * step)));
        }
        return best;
    }

    // a lake's or river's water standing over the ground at a column, or Integer.MIN_VALUE
    private static int receivingAt(int x, int z) {
        int w = Math.max(MiddleEarthHeightMap.waterHeight(MiddleEarthHeightMap.getBiomeFromMap(x, z), x, z), MiddleEarthHeightMap.riverWaterY(x, z));
        return w > groundTop(x, z) ? w : Integer.MIN_VALUE;
    }

    // {distance along (negative inside the cave), offset along the minor axis, water top y, distance from the line, leg}
    private static float[] nearest(Stream s, float x, float z) {
        float best = Float.MAX_VALUE, along = 0, off = 0, leg = 0;
        float[][] p = s.pts;
        int last = p.length - 1;
        for (int i = 1; i <= last; i++) {
            float ax = p[i - 1][0], az = p[i - 1][1], ux = s.dir[i - 1][0], uz = s.dir[i - 1][1], l = s.len[i - 1];
            float t = (x - ax) * ux + (z - az) * uz;
            float lo = i == 1 ? (s.caveDepth > 0 ? -s.caveDepth - BACK : 0) : 0, hi = i == last ? l + widest(s) : l;
            t = MathHelper.clamp(t, lo, hi);
            float ex = x - (ax + ux * t), ez = z - (az + uz * t);
            float d2 = ex * ex + ez * ez;
            if (d2 < best) {
                best = d2;
                along = s.start[i - 1] + t;
                off = (ex * uz - ez * ux) / Math.max(Math.abs(ux), Math.abs(uz));
                leg = i - 1;
            }
        }
        return new float[]{along, off, water(s, along), (float) Math.sqrt(best), leg};
    }

    // the water top at a distance along: drawn in the tunnel, graded on the open course
    private static float water(Stream s, float along) {
        Graded g = graded();
        float[] lv = g.level[s.id];
        if (along < g.mouth[s.id]) return pointAt(s, Math.max(along, -s.caveDepth))[2];
        return lv[MathHelper.clamp(Math.round(along), 0, lv.length - 1)];
    }

    private static float mouth(Stream s) {
        return graded().mouth[s.id];
    }

    private static Stream at(int x, int z) {
        for (Stream s : STREAMS)
            if (x >= s.minX && x <= s.maxX && z >= s.minZ && z <= s.maxZ) return s;
        return null;
    }

    // a lake's or river's own water over this column: the stream has ended
    private static boolean inReceivingWater(int x, int z) {
        return receivingAt(x, z) != Integer.MIN_VALUE;
    }

    /** Whether a column holds the stream's open water (its top block is to be water). */
    public static boolean stream(int x, int z) {
        Stream s = at(x, z);
        if (s == null) return false;
        float[] n = nearest(s, x + 0.5f, z + 0.5f);
        if (n[0] < mouth(s) || n[0] > s.length || !inChannel(s, n)) return false;
        return !inReceivingWater(x, z);
    }

    private static boolean inChannel(Stream s, float[] n) {
        float half = halfAt(s, n[0]);
        return n[1] >= -half && n[1] < half;
    }

    /**
     * A stream's course at a column of its water, open or in its tunnel: out (five long) gets the downstream direction
     * (x, z), the fall per block along it over the few blocks round the column, the distance along the course and the
     * water's half width there. False off every stream's water.
     */
    public static boolean course(int x, int z, float[] out) {
        Stream s = at(x, z);
        if (s == null) return false;
        float[] n = nearest(s, x + 0.5f, z + 0.5f);
        if (n[0] < -s.caveDepth || n[0] > s.length || !inChannel(s, n) || inReceivingWater(x, z)) return false;
        int leg = 0;
        while (leg < s.len.length - 1 && n[0] > s.start[leg + 1]) leg++;
        float from = Math.max(-s.caveDepth, n[0] - SLOPE_SPAN), to = Math.min(s.length, n[0] + SLOPE_SPAN);
        out[0] = s.dir[leg][0];
        out[1] = s.dir[leg][1];
        out[2] = to > from ? Math.max(0, water(s, from) - water(s, to)) / (to - from) : 0;
        out[3] = n[0];
        out[4] = halfAt(s, n[0]);
        return true;
    }

    /** The y of a stream's open water top at a column, or Integer.MIN_VALUE off its course. */
    public static int waterTop(int x, int z) {
        Stream s = at(x, z);
        if (s == null) return Integer.MIN_VALUE;
        float[] n = nearest(s, x + 0.5f, z + 0.5f);
        if (n[0] < mouth(s) || n[0] > s.length || !inChannel(s, n)) return Integer.MIN_VALUE;
        if (inReceivingWater(x, z)) return Integer.MIN_VALUE;
        return Math.round(n[2]);
    }

    /** The ground under and beside a stream's open course: the bed a block under the water, the banks over it. */
    static float carve(int x, int z, float height) {
        if (STREAMS.isEmpty()) return height;
        Stream s = at(x, z);
        if (s == null) return height;
        float[] n = nearest(s, x + 0.5f, z + 0.5f);
        if (n[0] > s.length + widest(s)) return height;
        int top = Math.round(n[2]); // the water's top face
        if (n[0] < mouth(s)) return s.caveDepth > 0 ? overTunnel(s, n, top, height) : height;
        if (inReceivingWater(x, z)) return height;
        float off = Math.abs(n[1]), half = halfAt(s, n[0]);
        // the column writer takes heights whole: half a block of margin keeps the truncation on the right side
        float bed = top - s.depth - MiddleEarthChunkGenerator.DIRT_HEIGHT + 0.5f;
        float bank = top - 1 - MiddleEarthChunkGenerator.DIRT_HEIGHT + 0.5f; // flush with the water's top, no lip
        if (n[1] >= -half && n[1] < half) return bed;
        if (s.ease > 0) {
            float d = off - half, eased = bankFace(s, n, x, z, d) - 1 - MiddleEarthChunkGenerator.DIRT_HEIGHT + 0.5f;
            return easedBank(height, eased, d, s.ease, Math.min(1, (n[0] - mouth(s)) / MOUTH_EASE));
        }
        if (off < half + BANK) return Math.max(height, bank);
        if (off < half + BANK + FADE) return Math.max(height, MathHelper.lerp((off - half - BANK) / FADE, bank, height));
        return height;
    }

    /**
     * The water face an eased bank column is graded to: the water of the channel's edge column straight in along the
     * minor axis, not of the column's own nearest point (which, beside a diagonal course, lies further down it and at a
     * fall stands lower), and within BESIDE of the water's edge never under the water directly beside it (a diagonal
     * course puts open water beside a column up to two blocks out along the minor axis).
     */
    private static int bankFace(Stream s, float[] n, int x, int z, float d) {
        int face = edgeFace(s, n, x, z);
        if (d < BESIDE) {
            face = Math.max(face, waterTop(x + 1, z));
            face = Math.max(face, waterTop(x - 1, z));
            face = Math.max(face, waterTop(x, z + 1));
            face = Math.max(face, waterTop(x, z - 1));
        }
        return face == Integer.MIN_VALUE ? Math.round(n[2]) : face;
    }

    // the water face of the first channel column in from a bank column along the minor axis, or Integer.MIN_VALUE where
    // that column isn't open channel
    private static int edgeFace(Stream s, float[] n, int x, int z) {
        int leg = (int) n[4];
        float ux = s.dir[leg][0], uz = s.dir[leg][1], half = halfAt(s, n[0]);
        int k = (int) Math.floor(Math.abs(n[1]) - half) + 1, side = n[1] < 0 ? -1 : 1;
        // a step along the minor axis moves the offset by one: along z it falls with ux's sign, along x it rises with uz's
        int ex = x, ez = z;
        if (Math.abs(ux) >= Math.abs(uz)) ez += side * (ux < 0 ? -1 : 1) * k;
        else ex -= side * (uz < 0 ? -1 : 1) * k;
        float[] e = nearest(s, ex + 0.5f, ez + 0.5f);
        if (e[0] < mouth(s) || e[0] > s.length || !inChannel(s, e)) return Integer.MIN_VALUE;
        return Math.round(e[2]);
    }

    /** The water face a dry column beside an eased stream is graded to, or Integer.MIN_VALUE where none is. */
    public static int bankFace(int x, int z) {
        Stream s = at(x, z);
        if (s == null || s.ease <= 0) return Integer.MIN_VALUE;
        float[] n = nearest(s, x + 0.5f, z + 0.5f);
        if (n[0] < mouth(s) || n[0] > s.length + widest(s) || inChannel(s, n) || inReceivingWater(x, z)) return Integer.MIN_VALUE;
        return bankFace(s, n, x, z, Math.abs(n[1]) - halfAt(s, n[0]));
    }

    /**
     * Eased ground d blocks out from the water's edge, bank being the height flush with the water: no higher than
     * bank + easedRise(d), no lower than bank until HOLD and 1:2 below it after. Ground above the band is cut by the
     * share cut (0 keeps it), ground below is filled; over the last EASE_FADE blocks of reach the result hands back to
     * the natural height.
     */
    public static float easedBank(float height, float bank, float d, float reach, float cut) {
        float hi = bank + easedRise(d), lo = bank - Math.max(0, d - HOLD) / 2;
        float shaped = height < lo ? lo : height > hi ? height + cut * (hi - height) : height;
        float hand = Math.clamp((reach - d) / EASE_FADE, 0f, 1f);
        return height + hand * (shaped - height);
    }

    /** how far an eased bank may stand over the water d blocks out from its edge */
    public static float easedRise(float d) {
        if (d < SHELF) return 0;
        if (d < GENTLE_TO) return (d - SHELF) / 4;
        if (d < STEEP_TO) return (GENTLE_TO - SHELF) / 4 + (d - GENTLE_TO) / 2;
        return (GENTLE_TO - SHELF) / 4 + (STEEP_TO - GENTLE_TO) / 2 + (d - STEEP_TO);
    }

    // rock enough over the tunnel for its arch and crust: level over it and back into the slope behind, then 1:1 down
    private static float overTunnel(Stream s, float[] n, int top, float height) {
        float need = top + s.caveRoof + CRUST + 1 - MiddleEarthChunkGenerator.DIRT_HEIGHT;
        if (height >= need) return height;
        float core = s.caveHalf + 1;
        float out = Math.max(0, n[3] - core);
        if (out > RAISE_REACH) return height;
        return Math.max(height, need - out);
    }

    /** Whether other caves must keep out of this block: the rock round a stream's tunnel and under its first open run. */
    public static boolean quiet(int x, int y, int z) {
        for (Stream s : STREAMS) {
            if (s.caveDepth <= 0 || y < s.caveMinY - QUIET || y > s.caveMaxY + QUIET || x < s.caveMinX - QUIET || x > s.caveMaxX + QUIET
                    || z < s.caveMinZ - QUIET || z > s.caveMaxZ + QUIET)
                continue;
            float[] n = nearest(s, x + 0.5f, z + 0.5f);
            if (n[0] > mouth(s) + 1 + QUIET || n[0] < -s.caveDepth - QUIET) continue;
            int top = Math.round(n[2]);
            if (y < top - s.depth - QUIET || y > top + s.caveRoof + QUIET) continue;
            if (Math.abs(n[1]) < Math.max(s.caveHalf, halfAt(s, n[0])) + QUIET) return true;
        }
        return false;
    }

    /** The tunnel a stream leaves: WATER in its channel, AIR under its arched roof, NONE elsewhere. */
    public static int caveState(int x, int y, int z) {
        for (Stream s : STREAMS) {
            if (s.caveDepth <= 0 || y < s.caveMinY || y > s.caveMaxY || x < s.caveMinX || x > s.caveMaxX || z < s.caveMinZ || z > s.caveMaxZ)
                continue;
            float[] n = nearest(s, x + 0.5f, z + 0.5f);
            float along = n[0], mouth = mouth(s);
            if (along >= mouth + 1 || along < -s.caveDepth) continue;
            int top = Math.round(n[2]);
            if (y < top - s.depth || y > top + s.caveRoof) continue;
            float ground = MiddleEarthHeightMap.getHeight(x, z) + MiddleEarthChunkGenerator.DIRT_HEIGHT;
            if (along > mouth - 1 && ground < y + 1) continue; // the mouth opens to the air
            if (along <= mouth - 1) if (y >= ground - CRUST) continue; // never through the hill's skin
            float back = MathHelper.clamp((along + s.caveDepth) / s.caveHalf, 0f, 1f);
            float half = s.caveHalf * (float) Math.sqrt(back * (2 - back));
            if (y < top) return inChannel(s, n) && back > 0 ? WATER : NONE;
            float rise = (y - top) / s.caveRoof;
            return Math.abs(n[1]) < half * (float) Math.sqrt(1 - rise * rise) ? AIR : NONE;
        }
        return NONE;
    }

    /** One line per stream for tests and logs: where its tunnel opens, its water at the mouth and end, its biggest fall. */
    public static List<String> describe() {
        List<String> out = new ArrayList<>();
        Graded g = graded();
        for (Stream s : STREAMS) {
            float[] lv = g.level[s.id];
            int open = (int) g.mouth[s.id];
            float fall = 0, raise = 0, drawnEnd = s.pts[s.pts.length - 1][2];
            for (int a = Math.max(1, open + 1); a < lv.length; a++) fall = Math.max(fall, lv[a - 1] - lv[a]);
            if (s.caveDepth > 0) {
                for (float a = -s.caveDepth - BACK; a < open; a += 1) {
                    float[] p = pointAt(s, a);
                    float need = Math.round(water(s, a)) + s.caveRoof + CRUST + 1;
                    raise = Math.max(raise, need - groundTop(Math.round(p[0]), Math.round(p[1])));
                }
            }
            out.add("%s: tunnel opens %d blocks along; water %.0f there, %.0f at the end (drawn %.0f); biggest fall %.0f; most hill raised over the tunnel %.1f; runs into water at %s"
                    .formatted(nameOf(s), open, lv[Math.min(open, lv.length - 1)], lv[lv.length - 1], drawnEnd, fall, raise,
                            receiving(s) == Integer.MIN_VALUE ? "none" : String.valueOf(receiving(s))));
            // the last stretch, where it meets the water it runs into
            StringBuilder tail = new StringBuilder("  last stretch (along: water top / lowest ground across / in the receiving water):");
            for (int a = Math.max(open, lv.length - 80); a < lv.length; a += 4) {
                float[] p = pointAt(s, a);
                float low = lowestAcross(s, p, a);
                tail.append(" %d: %.0f/%s%s".formatted(a, lv[a] + 1, low == Float.MAX_VALUE ? "lake" : "%.0f".formatted(low),
                        inReceivingWater(Math.round(p[0]), Math.round(p[1])) ? "w" : ""));
            }
            out.add(tail.toString());
        }
        return out;
    }

    /** How far a column lies from a stream's drawn line, or Float.MAX_VALUE beyond every stream's reach. */
    public static float distanceToCourse(int x, int z) {
        Stream s = at(x, z);
        return s == null ? Float.MAX_VALUE : nearest(s, x + 0.5f, z + 0.5f)[3];
    }

    /** Every open-course column's water top against the ground beside it: the largest height water stands over its bank. */
    public static float highestOverGround() {
        float worst = Float.NEGATIVE_INFINITY;
        Graded g = graded();
        for (Stream s : STREAMS) {
            float[] lv = g.level[s.id];
            int into = s.ease > 0 ? receiving(s) : Integer.MIN_VALUE;
            for (int a = (int) g.mouth[s.id]; a < lv.length; a++) {
                float[] p = pointAt(s, a);
                if (inReceivingWater(Math.round(p[0]), Math.round(p[1]))) continue;
                float low = lowestAcross(s, p, a);
                // an eased stream's last stretch level with the water it runs into, on ground at that water's level, is flush
                if (into != Integer.MIN_VALUE && lv[a] == into + 1 && low >= into) continue;
                float over = lv[a] + 1 - low;
                if (over > worst) {
                    worst = over;
                    worstWhere = "%s at %d blocks along (x %d, z %d): water top %.1f, lowest ground across %.1f, receiving water %d"
                        .formatted(nameOf(s), a, Math.round(p[0]), Math.round(p[1]), lv[a] + 1, lowestAcross(s, p, a), receiving(s));
                }
            }
        }
        return worst;
    }

    private static String worstWhere = "none";

    /** Where highestOverGround found its worst column; for the test log. */
    public static String highestOverGroundWhere() {
        return worstWhere;
    }

    private static String nameOf(Stream s) {
        return s.id < NAMES.size() ? NAMES.get(s.id) : "stream " + s.id;
    }

    private static List<Stream> load() {
        List<Stream> out = new ArrayList<>();
        Path file = Path.of(MiddleEarthMapConfigs.MOD_DATA, "relief", "lore_streams.json");
        if (!ReliefLayer.ENABLED || !Files.exists(file)) return out;
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonObject doc = JsonParser.parseReader(r).getAsJsonObject();
            for (JsonElement e : doc.getAsJsonArray("streams")) {
                JsonObject o = e.getAsJsonObject();
                JsonArray pa = o.getAsJsonArray("points");
                float caveDepth = 0, caveHalf = 2.5f, caveRoof = 4.5f, half = HALF, halfEnd = -1, widen = 0;
                int depth = 1;
                float ease = 0;
                if (o.has("banks")) ease = Math.max(0, o.getAsJsonObject("banks").get("reach").getAsFloat());
                if (o.has("water")) {
                    JsonObject w = o.getAsJsonObject("water");
                    if (w.has("half_width")) half = w.get("half_width").getAsFloat();
                    if (w.has("depth")) depth = Math.max(1, w.get("depth").getAsInt());
                    if (w.has("end_half_width")) halfEnd = w.get("end_half_width").getAsFloat();
                    if (w.has("widen_over")) widen = Math.max(0, w.get("widen_over").getAsFloat());
                }
                if (halfEnd < 0) {
                    halfEnd = half;
                    widen = 0;
                }
                if (o.has("cave")) {
                    JsonObject c = o.getAsJsonObject("cave");
                    caveDepth = c.get("depth").getAsFloat();
                    if (c.has("half_width")) caveHalf = c.get("half_width").getAsFloat();
                    if (c.has("roof")) caveRoof = c.get("roof").getAsFloat();
                }
                List<float[]> raw = new ArrayList<>();
                for (JsonElement pe : pa) {
                    JsonArray a = pe.getAsJsonArray();
                    float[] p = {a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat()};
                    if (!raw.isEmpty() && Math.hypot(p[0] - raw.getLast()[0], p[1] - raw.getLast()[1]) < 0.5) continue;
                    raw.add(p);
                }
                if (raw.size() < 2) continue;
                float[][] pts = raw.toArray(new float[0][]);
                // never rising downstream, whatever the file says
                for (int i = 1; i < pts.length; i++) pts[i][2] = Math.min(pts[i][2], pts[i - 1][2]);
                float[] start = new float[pts.length], len = new float[pts.length - 1];
                float[][] dir = new float[pts.length - 1][];
                for (int i = 1; i < pts.length; i++) {
                    float dx = pts[i][0] - pts[i - 1][0], dz = pts[i][1] - pts[i - 1][1];
                    len[i - 1] = (float) Math.sqrt(dx * dx + dz * dz);
                    dir[i - 1] = new float[]{dx / len[i - 1], dz / len[i - 1]};
                    start[i] = start[i - 1] + len[i - 1];
                }
                // the raised hill over a tunnel reaches further than the banks
                float reach = Math.max(Math.max(half, halfEnd) * 1.5f + BANK + FADE + 2, caveDepth > 0 ? caveHalf + 1 + RAISE_REACH + 2 : 0);
                // and eased banks reach their own distance past the water
                if (ease > 0) reach = Math.max(reach, Math.max(half, halfEnd) + ease + 2);
                float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, minZ = Float.MAX_VALUE, maxZ = -Float.MAX_VALUE;
                for (float[] p : pts) {
                    minX = Math.min(minX, p[0]);
                    maxX = Math.max(maxX, p[0]);
                    minZ = Math.min(minZ, p[1]);
                    maxZ = Math.max(maxZ, p[1]);
                }
                // the tunnel's box: from `depth` behind the first point to CAVE_RUN down the course
                float cr = caveHalf + 2;
                float bx0 = pts[0][0] - dir[0][0] * caveDepth, bz0 = pts[0][1] - dir[0][1] * caveDepth;
                float cMinX = bx0, cMaxX = bx0, cMinZ = bz0, cMaxZ = bz0, lowTop = pts[0][2];
                for (int i = 0; i < pts.length && start[i] <= CAVE_RUN + len[Math.min(i, len.length - 1)]; i++) {
                    cMinX = Math.min(cMinX, pts[i][0]);
                    cMaxX = Math.max(cMaxX, pts[i][0]);
                    cMinZ = Math.min(cMinZ, pts[i][1]);
                    cMaxZ = Math.max(cMaxZ, pts[i][1]);
                    lowTop = Math.min(lowTop, pts[i][2]);
                }
                // the raised hill runs on BACK behind the tunnel's end
                float back = caveDepth > 0 ? caveDepth + BACK : 0;
                float hx = pts[0][0] - dir[0][0] * back, hz = pts[0][1] - dir[0][1] * back;
                minX = Math.min(minX, hx);
                maxX = Math.max(maxX, hx);
                minZ = Math.min(minZ, hz);
                maxZ = Math.max(maxZ, hz);
                NAMES.add(o.has("name") ? o.get("name").getAsString() : "stream " + out.size());
                out.add(new Stream(out.size(), pts, start, dir, len, start[pts.length - 1], half, halfEnd, widen, depth, caveDepth, caveHalf, caveRoof,
                        (int) Math.floor(minX - reach), (int) Math.ceil(maxX + reach), (int) Math.floor(minZ - reach), (int) Math.ceil(maxZ + reach),
                        (int) Math.floor(cMinX - cr), (int) Math.ceil(cMaxX + cr), (int) Math.floor(cMinZ - cr), (int) Math.ceil(cMaxZ + cr),
                        Math.round(lowTop) - depth - 1, Math.round(pts[0][2]) + (int) Math.ceil(caveRoof) + 1, ease));
            }
            MiddleEarth.LOGGER.logInfoMsg("Lore streams: %s".formatted(out.size()));
        } catch (Exception e) {
            MiddleEarth.LOGGER.logError("Lore streams: couldn't read %s".formatted(file), e);
        }
        return out;
    }
}

package net.sevenstars.middleearth.client.clouds;

/**
 * The lowest height any cloud could reach around each texel of the weather map, worked out from the same 8-bit values
 * the cloud shader reads, so the shader can drop a ray that stays under it without marching it. The bound holds for
 * every weather the uniforms can bring (rain and thunder at their worst) and for any wind heading, so it stays valid
 * until the map itself is rebuilt, and is built and uploaded with it.
 *
 * Three channels, each dilated so one read at the ray's start covers the whole of a short ray:
 *  main: the main layer and its storm shelf, the Reek's base where it lies
 *  mist: valley mist, where the map has any
 *  caps: summit caps, lee banners and slope belts, where the map has any
 * Heights are stored rounded down to {@link #STEP}-block steps above {@link #BOTTOM}, so a floor under y 0 (the Reek's
 * base blending toward an empty neighbour, mist on a floor at 0) keeps its height; {@link #NONE} means no such cloud
 * nearby. No channel can put a cloud under {@code BOTTOM}: every height it reads is a 0-1 value times a positive scale.
 */
public final class CloudFloor {
    public static final int STEP = 5;
    public static final int NONE = 255;
    public static final int BOTTOM = -256;
    /** Texels a ray may travel from its start: covers {@code REACH} blocks at 128 blocks a texel, plus the bilinear read. */
    public static final int FOOTPRINT = 4;
    /** The longest ray the shader drops this way, in blocks. */
    public static final int REACH = 384;
    // how far the shader's own sky reads can lower a cloud below the map's values
    private static final float RAIN_DROP = 40;      // rain from fronts (strength up to 2) times 20
    private static final float SHELF = 90;          // a storm's shelf hangs this far under the base
    private static final float BASE_LIFT = 250;     // the base over the smoothed valley floor
    private static final float BASE_RANGE = 100;    // the weather's base offset, 0-1 in the map
    private static final float MIST_DIP = 4;
    private static final float CAP_DEPTH = 130, CAP_FLOOR = 120;
    private static final float BANNER_DEPTH = 170, BANNER_FLOOR = 130;
    private static final float BELT_FLOOR = 255;
    // a banner reads the summit up to 360 blocks upwind of a point
    private static final int BANNER_TEXELS = 4;
    private static final float TERRAIN_SCALE = 1024, REEK_SCALE = 1280;

    private CloudFloor() {
    }

    /** The byte the GPU holds for a 0-1 channel value. */
    public static int toByte(float v) {
        return Math.max(0, Math.min(255, Math.round(v * 255)));
    }

    /**
     * Builds the three floor channels, each as the 0-1 value whose byte is the height in {@link #STEP}-block steps.
     *
     * @param baseSmooth    the smoothed valley floor (y / 1024), the shader's base smooth red
     * @param baseOffset    the weather's base offset, the shader's weather smooth blue
     * @param reekDensity   the Reek's density
     * @param reekBase      the Reek's base (y / 1280)
     * @param valleyFloor   the terrain floor (y / 1024)
     * @param mist          the mist share
     * @param caps          the caps share
     * @param summit        the terrain summit (y / 1024)
     */
    public static float[][] build(int size, float[] baseSmooth, float[] baseOffset, float[] reekDensity, float[] reekBase,
                                  float[] valleyFloor, float[] mist, float[] caps, float[] summit) {
        float[] main = new float[size * size], mistFloor = new float[size * size], capFloor = new float[size * size];
        float[] baseMin = minAround(size, unorm(baseSmooth), 1), offsetMin = minAround(size, unorm(baseOffset), 1);
        float[] reekMin = minAround(size, unorm(reekBase), 1), reekMax = maxAround(size, unorm(reekDensity), 1);
        float[] floorMin = minAround(size, unorm(valleyFloor), 1), mistMax = maxAround(size, unorm(mist), 1);
        float[] capsMax = maxAround(size, unorm(caps), 1);
        float[] summitNear = minAround(size, unorm(summit), 1), summitUpwind = minAround(size, unorm(summit), BANNER_TEXELS);
        for (int i = 0; i < size * size; i++) {
            float base = baseMin[i] * TERRAIN_SCALE + BASE_LIFT + offsetMin[i] * BASE_RANGE;
            if (reekMax[i] > 0) base = Math.min(base, reekMin[i] * REEK_SCALE);
            main[i] = base - RAIN_DROP - SHELF;
            mistFloor[i] = mistMax[i] > 0 ? floorMin[i] * TERRAIN_SCALE - MIST_DIP : Float.MAX_VALUE;
            capFloor[i] = capsMax[i] > 0 ? Math.min(BELT_FLOOR, Math.min(Math.max(CAP_FLOOR, summitNear[i] * TERRAIN_SCALE - CAP_DEPTH),
                    Math.max(BANNER_FLOOR, summitUpwind[i] * TERRAIN_SCALE - BANNER_DEPTH))) : Float.MAX_VALUE;
        }
        return new float[][]{encode(minAround(size, main, FOOTPRINT)), encode(minAround(size, mistFloor, FOOTPRINT)),
                encode(minAround(size, capFloor, FOOTPRINT))};
    }

    /** The height a stored floor value stands for, as the shader decodes it. */
    public static float decode(float stored) {
        return toByte(stored) * STEP + BOTTOM;
    }

    private static float[] unorm(float[] channel) {
        float[] q = new float[channel.length];
        for (int i = 0; i < q.length; i++) q[i] = toByte(channel[i]) / 255f;
        return q;
    }

    private static float[] encode(float[] heights) {
        float[] out = new float[heights.length];
        for (int i = 0; i < out.length; i++) {
            int steps = heights[i] == Float.MAX_VALUE ? NONE : (int) Math.max(0, Math.min(NONE, Math.floor((heights[i] - BOTTOM) / STEP)));
            out[i] = steps / 255f;
        }
        return out;
    }

    static float[] minAround(int size, float[] v, int radius) {
        return around(size, v, radius, true);
    }

    static float[] maxAround(int size, float[] v, int radius) {
        return around(size, v, radius, false);
    }

    // a square min or max filter, clamped at the edges as the texture reads are, as a row pass then a column pass
    private static float[] around(int size, float[] v, int radius, boolean min) {
        float[] rows = new float[v.length], out = new float[v.length];
        for (int z = 0; z < size; z++) {
            for (int x = 0; x < size; x++) {
                float m = v[z * size + x];
                for (int d = -radius; d <= radius; d++) {
                    float o = v[z * size + Math.max(0, Math.min(size - 1, x + d))];
                    m = min ? Math.min(m, o) : Math.max(m, o);
                }
                rows[z * size + x] = m;
            }
        }
        for (int z = 0; z < size; z++) {
            for (int x = 0; x < size; x++) {
                float m = rows[z * size + x];
                for (int d = -radius; d <= radius; d++) {
                    float o = rows[Math.max(0, Math.min(size - 1, z + d)) * size + x];
                    m = min ? Math.min(m, o) : Math.max(m, o);
                }
                out[z * size + x] = m;
            }
        }
        return out;
    }
}

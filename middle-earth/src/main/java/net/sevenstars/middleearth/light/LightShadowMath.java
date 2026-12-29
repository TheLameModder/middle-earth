package net.sevenstars.middleearth.light;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.world.chunk.ChunkSection;
import net.sevenstars.middleearth.block.special.beamlight.BeamLightBlock;
import org.joml.Matrix4f;

/**
 * The pure maths behind the light-source shadows: the six-face layout of each light's depth maps in the shared atlas,
 * the face projections, how lights are ranked and faded, and the block-light falloff the shader applies. Free of
 * client classes so the rules can be checked without a window.
 */
public final class LightShadowMath {
    public static final int FACE_COUNT = 6;
    public static final float NEAR = 0.5f;
    // a light whose faces are drawn holds its place until a rival is clearly brighter
    public static final float DRAWN_BONUS = 2;
    // glowing full blocks cast no shadow, so they give way to lights that do
    public static final float PLAIN_PENALTY = 4;
    public static final float OWN_SCORE = 1000;
    public static final float DISTANCE_WEIGHT = 0.3f;

    // per face: forward, right, up. me_shadow_contact.fsh keeps the same table
    private static final float[][] FACES = {
            {1, 0, 0, 0, 0, -1, 0, 1, 0},
            {-1, 0, 0, 0, 0, 1, 0, 1, 0},
            {0, 1, 0, 1, 0, 0, 0, 0, -1},
            {0, -1, 0, 1, 0, 0, 0, 0, 1},
            {0, 0, 1, 1, 0, 0, 0, 1, 0},
            {0, 0, -1, -1, 0, 0, 0, 1, 0}};

    private LightShadowMath() {
    }

    /** Component k of face f's basis: 0-2 forward, 3-5 right, 6-8 up. */
    public static float basis(int f, int k) {
        return FACES[f][k];
    }

    public static int atlasWidth(int faceSize) {
        return faceSize * 6;
    }

    public static int atlasHeight(int faceSize, int tiles) {
        return faceSize * 2 * ((tiles + 1) / 2);
    }

    /** Each tile is 3 by 2 faces, two tiles to a row. */
    public static int tileX(int tile, int faceSize) {
        return (tile % 2) * 3 * faceSize;
    }

    public static int tileY(int tile, int faceSize) {
        return (tile / 2) * 2 * faceSize;
    }

    /** Clip matrix for one face, squeezed into its square of a w by h target; positions come relative to the anchor block. */
    public static Matrix4f faceMatrix(int f, int ox, int oy, int w, int h, int faceSize, float lx, float ly, float lz, float far) {
        float[] b = FACES[f];
        int px = ox + (f % 3) * faceSize, py = oy + (f / 3) * faceSize;
        float sx = faceSize / (float) w, sy = faceSize / (float) h;
        Matrix4f tile = new Matrix4f().m00(sx).m11(sy).m30((px + faceSize * 0.5f) / w * 2 - 1).m31((py + faceSize * 0.5f) / h * 2 - 1);
        Matrix4f proj = new Matrix4f().setPerspective((float) (Math.PI / 2), 1, NEAR, far);
        // rows: right, up, back
        Matrix4f view = new Matrix4f(b[3], b[6], -b[0], 0, b[4], b[7], -b[1], 0, b[5], b[8], -b[2], 0, 0, 0, 0, 1);
        return tile.mul(proj).mul(view).translate(-lx, -ly, -lz);
    }

    /** Whether a section (its low corner relative to the light) can reach into a face's 90-degree view. */
    public static boolean inFace(int f, float[] lo, float far) {
        float[] b = FACES[f];
        int axis = b[0] != 0 ? 0 : b[1] != 0 ? 1 : 2;
        float sign = b[axis];
        float a0 = lo[axis] * sign, a1 = (lo[axis] + 16) * sign;
        float ahead = Math.max(a0, a1);
        if (ahead <= NEAR || Math.min(a0, a1) >= far) return false;
        for (int k = 0; k < 3; k++) {
            if (k == axis) continue;
            if (lo[k] > ahead || lo[k] + 16 < -ahead) return false;
        }
        return true;
    }

    /** A light's rank: your own first, then brighter and nearer, drawn ones held, shadowless ones last. */
    public static float score(int level, double distance, boolean own, boolean mapped, boolean plain) {
        if (own) return OWN_SCORE;
        return level - DISTANCE_WEIGHT * (float) distance + (mapped ? DRAWN_BONUS : 0) - (plain ? PLAIN_PENALTY : 0);
    }

    /** Strength between 0 and 1 from the fade-in start and, while leaving, the fade-out start; -1 for never shown. */
    public static float strength(long fadeStart, boolean leaving, long leaveStart, long now, long fadeNs) {
        if (fadeStart < 0) return 0;
        float in = Math.min(1, (now - fadeStart) / (float) fadeNs);
        return leaving ? Math.max(0, Math.min(in, 1 - (now - leaveStart) / (float) fadeNs)) : in;
    }

    /** The fade-in start that carries on from the strength a returning light had reached. */
    public static long resumedFadeStart(float strength, long now, long fadeNs) {
        return now - (long) (strength * fadeNs);
    }

    /** Mirrors levelBright in me_shadow_contact.fsh: how bright a block-light level looks. */
    public static float levelBright(float level) {
        float x = Math.clamp(level / 15f, 0f, 1f);
        return x / (4 - 3 * x) + 0.03f;
    }

    /** The share of a point's block light kept when its brightest reach is base and what survives the shadows is kept. */
    public static float factor(float base, float kept) {
        if (base <= 0) return 1;
        return levelBright(kept) / levelBright(base);
    }

    /** A section's blocks hashed, carried lights' invisible light blocks counted as air, so light alone never changes it. */
    public static int blocksHash(ChunkSection section) {
        int air = Block.getRawIdFromState(Blocks.AIR.getDefaultState());
        int h = 1;
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    BlockState state = section.getBlockState(x, y, z);
                    h = h * 31 + (state.getBlock() instanceof BeamLightBlock ? air : Block.getRawIdFromState(state));
                }
            }
        }
        return h;
    }
}

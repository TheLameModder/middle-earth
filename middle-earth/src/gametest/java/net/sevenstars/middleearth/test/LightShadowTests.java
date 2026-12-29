package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CropBlock;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.SnowBlock;
import net.minecraft.test.TestContext;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.PalettesFactory;
import net.sevenstars.middleearth.block.registration.DecorativeBlockRegistryME;
import net.sevenstars.middleearth.light.LightShadowMath;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** Light-source shadow rules: what redraws a light's faces, the atlas layout, the face projections, ranking, fading and falloff. */
public class LightShadowTests {
    private static final int[] FACE_SIZES = {128, 256, 320};
    private static final int[] TILE_COUNTS = {3, 6, 8};
    private static final long FADE_NS = 250_000_000L;
    private static final float FAR = 16;
    private static final float EPSILON = 1e-3f;

    @GameTest
    public void shapeChangesAlterTheHashButLightDoesNot(TestContext context) {
        PalettesFactory palettes = PalettesFactory.fromRegistryManager(context.getWorld().getRegistryManager());
        BlockState door = Blocks.OAK_DOOR.getDefaultState();
        BlockState wheat = Blocks.WHEAT.getDefaultState();
        BlockState snow = Blocks.SNOW.getDefaultState();
        BlockState beam = DecorativeBlockRegistryME.BEAM_LIGHT.getDefaultState();

        int base = LightShadowMath.blocksHash(room(palettes, door, wheat, snow, Blocks.AIR.getDefaultState()));
        context.assertEquals(base, LightShadowMath.blocksHash(room(palettes, door, wheat, snow, Blocks.AIR.getDefaultState())), "same blocks");
        context.assertEquals(base, LightShadowMath.blocksHash(room(palettes, door, wheat, snow, beam)), "a carried light's block counts as air");
        context.assertTrue(base != LightShadowMath.blocksHash(room(palettes, door.with(DoorBlock.OPEN, true), wheat, snow, Blocks.AIR.getDefaultState())), "door opened");
        context.assertTrue(base != LightShadowMath.blocksHash(room(palettes, door, wheat.with(CropBlock.AGE, 3), snow, Blocks.AIR.getDefaultState())), "crop grown");
        context.assertTrue(base != LightShadowMath.blocksHash(room(palettes, door, wheat, snow.with(SnowBlock.LAYERS, 2), Blocks.AIR.getDefaultState())), "snow deepened");
        context.complete();
    }

    // a stone floor with a door, a crop, a snow layer and one more block where a carried light would sit
    private static ChunkSection room(PalettesFactory palettes, BlockState door, BlockState crop, BlockState snow, BlockState carried) {
        ChunkSection section = new ChunkSection(palettes);
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) section.setBlockState(x, 0, z, Blocks.STONE.getDefaultState(), false);
        section.setBlockState(3, 1, 3, door, false);
        section.setBlockState(6, 1, 6, crop, false);
        section.setBlockState(9, 1, 9, snow, false);
        section.setBlockState(12, 2, 12, carried, false);
        return section;
    }

    @GameTest
    public void tilesFitTheAtlasAndNeverOverlap(TestContext context) {
        for (int q = 0; q < FACE_SIZES.length; q++) {
            int face = FACE_SIZES[q], tiles = TILE_COUNTS[q];
            int w = LightShadowMath.atlasWidth(face), h = LightShadowMath.atlasHeight(face, tiles);
            for (int t = 0; t < tiles; t++) {
                int x = LightShadowMath.tileX(t, face), y = LightShadowMath.tileY(t, face);
                context.assertTrue(x >= 0 && y >= 0 && x + 3 * face <= w && y + 2 * face <= h, "tile " + t + " of " + tiles + " inside the atlas");
                for (int u = 0; u < t; u++) {
                    int ux = LightShadowMath.tileX(u, face), uy = LightShadowMath.tileY(u, face);
                    boolean apart = x >= ux + 3 * face || ux >= x + 3 * face || y >= uy + 2 * face || uy >= y + 2 * face;
                    context.assertTrue(apart, "tiles " + u + " and " + t + " of " + tiles + " overlap");
                }
            }
        }
        context.complete();
    }

    @GameTest
    public void facesProjectAsTheShaderReadsThem(TestContext context) {
        int face = 128, tiles = 3, tile = 1;
        int w = LightShadowMath.atlasWidth(face), h = LightShadowMath.atlasHeight(face, tiles);
        int ox = LightShadowMath.tileX(tile, face), oy = LightShadowMath.tileY(tile, face);
        for (int f = 0; f < LightShadowMath.FACE_COUNT; f++) {
            Matrix4f m = LightShadowMath.faceMatrix(f, ox, oy, w, h, face, 0, 0, 0, FAR);
            float cx = ox + (f % 3) * face + face * 0.5f, cy = oy + (f / 3) * face + face * 0.5f;
            Vector3f fwd = axis(f, 0), right = axis(f, 3), up = axis(f, 6);
            // off-centre points inside the face land where the shader looks: (d.R, d.U) / d.F across the face
            for (float[] o : new float[][]{{0, 0}, {0.6f, 0}, {0, -0.6f}, {-0.4f, 0.3f}}) {
                Vector3f d = new Vector3f(fwd).mul(4).add(new Vector3f(right).mul(o[0] * 4)).add(new Vector3f(up).mul(o[1] * 4));
                float[] px = pixel(m, d, w, h);
                context.assertTrue(px != null, "face " + f + " sees a point ahead of it");
                float ex = cx + d.dot(right) / d.dot(fwd) * face * 0.5f, ey = cy + d.dot(up) / d.dot(fwd) * face * 0.5f;
                context.assertTrue(Math.abs(px[0] - ex) < 0.5f && Math.abs(px[1] - ey) < 0.5f,
                        "face " + f + " at " + o[0] + "," + o[1] + ": " + px[0] + "," + px[1] + " not " + ex + "," + ey);
            }
            // a point straight ahead of any other face is outside this one
            for (int g = 0; g < LightShadowMath.FACE_COUNT; g++) {
                if (g == f) continue;
                float[] px = pixel(m, axis(g, 0).mul(4), w, h);
                boolean inside = px != null && Math.abs(px[0] - cx) < face * 0.5f && Math.abs(px[1] - cy) < face * 0.5f;
                context.assertTrue(!inside, "face " + f + " sees the point ahead of face " + g);
            }
            float near = depth(m, axis(f, 0).mul(2)), far = depth(m, axis(f, 0).mul(8));
            context.assertTrue(near < far && near > -1 && far < 1, "face " + f + " depth rises with distance: " + near + ", " + far);
        }
        context.complete();
    }

    private static Vector3f axis(int f, int k) {
        return new Vector3f(LightShadowMath.basis(f, k), LightShadowMath.basis(f, k + 1), LightShadowMath.basis(f, k + 2));
    }

    // the target pixel a point lands on, or null when it is behind the face
    private static float[] pixel(Matrix4f m, Vector3f p, int w, int h) {
        Vector4f c = m.transform(new Vector4f(p, 1));
        if (c.w <= EPSILON) return null;
        return new float[]{(c.x / c.w * 0.5f + 0.5f) * w, (c.y / c.w * 0.5f + 0.5f) * h};
    }

    private static float depth(Matrix4f m, Vector3f p) {
        Vector4f c = m.transform(new Vector4f(p, 1));
        return c.z / c.w;
    }

    @GameTest
    public void rankingFavoursShadowCastersAndHoldsDrawnLights(TestContext context) {
        float torch = LightShadowMath.score(12, 5, false, false, false);
        context.assertTrue(LightShadowMath.score(12, 5, false, false, true) < torch, "a glowing cube ranks below a torch like it");
        float held = LightShadowMath.score(12, 5, false, true, false);
        context.assertTrue(held > LightShadowMath.score(13, 5, false, false, false), "a drawn light holds against a slightly brighter rival");
        context.assertTrue(held < LightShadowMath.score(15, 5, false, false, false), "a much brighter rival still wins");
        context.assertTrue(LightShadowMath.score(1, 40, true, false, false) > LightShadowMath.score(15, 0, false, true, false), "your own light comes first");
        context.complete();
    }

    @GameTest
    public void aReturningLightKeepsItsStrength(TestContext context) {
        long leaveStart = FADE_NS, now = FADE_NS + FADE_NS / 2;
        float leaving = LightShadowMath.strength(0, true, leaveStart, now, FADE_NS);
        context.assertTrue(Math.abs(leaving - 0.5f) < EPSILON, "half faded out: " + leaving);
        long resumed = LightShadowMath.resumedFadeStart(leaving, now, FADE_NS);
        float back = LightShadowMath.strength(resumed, false, 0, now, FADE_NS);
        context.assertTrue(Math.abs(back - leaving) < EPSILON, "returns at " + back + ", not " + leaving);
        context.assertEquals(0f, LightShadowMath.strength(-1, false, 0, now, FADE_NS), "never shown");
        context.complete();
    }

    @GameTest
    public void falloffMatchesTheShader(TestContext context) {
        // pinned from levelBright in me_shadow_contact.fsh: change both together
        context.assertTrue(Math.abs(LightShadowMath.levelBright(0) - 0.03f) < EPSILON, "level 0");
        context.assertTrue(Math.abs(LightShadowMath.levelBright(7.5f) - 0.23f) < EPSILON, "level 7.5");
        context.assertTrue(Math.abs(LightShadowMath.levelBright(15) - 1.03f) < EPSILON, "level 15");
        context.assertTrue(Math.abs(LightShadowMath.factor(15, 7.5f) - 0.23f / 1.03f) < EPSILON, "half the light kept");
        context.assertEquals(1f, LightShadowMath.factor(9, 9), "nothing hidden");
        context.assertEquals(1f, LightShadowMath.factor(0, 0), "no block light");
        for (float base = 0.01f; base <= 15; base += 0.37f) {
            for (float kept = 0; kept <= base; kept += 0.5f) {
                float v = LightShadowMath.factor(base, kept);
                context.assertTrue(!Float.isNaN(v) && v > 0 && v <= 1 + EPSILON, "factor(" + base + ", " + kept + ") = " + v);
            }
        }
        context.complete();
    }
}

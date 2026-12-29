package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.fluid.FluidState;
import net.minecraft.fluid.Fluids;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockView;
import net.sevenstars.middleearth.features.water.WaterColumns;
import net.sevenstars.middleearth.features.water.WaterRipples;
import net.sevenstars.middleearth.features.water.WaterSurfaceCode;

import java.util.Arrays;
import java.util.Random;

/**
 * The water payload in the vertex normal: every code survives vanilla's byte rounding, and no real normal, from any
 * face, plant diagonal or rotated model element, is ever read as water. The depth it carries is read from the column
 * under each surface, and a change under water finds the surface that has to be re-meshed. The ripple tile repeats
 * without a seam, keeps its slope bounded and comes out the same every time.
 */
public class WaterSurfaceTests {
    private static final float[] ELEMENT_ANGLES = {-45f, -22.5f, 0f, 22.5f, 45f};

    @GameTest
    public void everyCodeRoundTrips(TestContext ctx) {
        for (int x = -63; x <= 63; x++) {
            for (int z = -63; z <= 63; z++) {
                for (int v = 0; v < 128; v++) {
                    int y = WaterSurfaceCode.yByte(v & 15, (v & 16) != 0, v >> 5);
                    int sx = stored(x), sy = stored(y), sz = stored(z);
                    if (sx != x || sy != y || sz != z) ctx.throwGameTestException("code " + x + "," + v + "," + z + " stored as " + sx + "," + sy + "," + sz);
                    if (!WaterSurfaceCode.isPayload(sx, sy, sz)) ctx.throwGameTestException("code " + x + "," + v + "," + z + " not read as water");
                    if (WaterSurfaceCode.yValue(sy) != v) ctx.throwGameTestException("y value " + v + " came back as " + WaterSurfaceCode.yValue(sy));
                }
            }
        }
        ctx.complete();
    }

    @GameTest
    public void fieldsDecode(TestContext ctx) {
        for (int c = 0; c < 16; c++) ctx.assertTrue(WaterSurfaceCode.depthCode(WaterSurfaceCode.depthOf(c)) == c, "depth code " + c);
        for (int b = -63; b <= 63; b++) ctx.assertTrue(WaterSurfaceCode.flowByte(WaterSurfaceCode.flowOf(b)) == b, "flow byte " + b);
        ctx.assertTrue(WaterSurfaceCode.flowByte(-9f) == -63 && WaterSurfaceCode.flowByte(9f) == 63, "flow saturates");
        int v = WaterSurfaceCode.yValue(WaterSurfaceCode.yByte(11, true, 2));
        ctx.assertTrue(WaterSurfaceCode.depthCodeOf(v) == 11 && WaterSurfaceCode.seaOf(v) && WaterSurfaceCode.frostOf(v) == 2, "y fields");
        ctx.assertTrue(!WaterSurfaceCode.isPayload(0, 0, 0), "a degenerate quad's zero normal is not water");
        ctx.complete();
    }

    @GameTest
    public void realNormalsAreNeverWater(TestContext ctx) {
        // the six faces, the cross-plant diagonals, and every model element rotation (-45..45 in 22.5 steps) of every
        // face about each axis
        float[][] faces = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        float d = (float) Math.sqrt(0.5);
        float[][] plants = {{d, 0, d}, {-d, 0, d}, {d, 0, -d}, {-d, 0, -d}};
        for (float[] n : plants) check(ctx, n[0], n[1], n[2]);
        for (float[] n : faces) {
            for (int axis = 0; axis < 3; axis++) {
                for (float deg : ELEMENT_ANGLES) {
                    float[] r = rotate(n, axis, (float) Math.toRadians(deg));
                    check(ctx, r[0], r[1], r[2]);
                }
            }
        }
        // a fine sweep over the whole sphere, then random directions
        for (int i = 0; i <= 720; i++) {
            double theta = Math.PI * i / 720;
            for (int j = 0; j < 1440; j++) {
                double phi = 2 * Math.PI * j / 1440;
                check(ctx, (float) (Math.sin(theta) * Math.cos(phi)), (float) Math.cos(theta), (float) (Math.sin(theta) * Math.sin(phi)));
            }
        }
        Random random = new Random(0x57A7E5L);
        for (int i = 0; i < 1_000_000; i++) {
            double x = random.nextGaussian(), y = random.nextGaussian(), z = random.nextGaussian();
            double len = Math.sqrt(x * x + y * y + z * z);
            if (len < 1e-9) continue;
            check(ctx, (float) (x / len), (float) (y / len), (float) (z / len));
        }
        ctx.complete();
    }

    // two columns over stone: a pond at x 0 (water y 10..14) and a deep channel at x 1 (water y 0..29)
    private static final int POND_BOTTOM = 10, POND_TOP = 14, DEEP_TOP = 29;
    private static final float SOURCE_HEIGHT = 8f / 9f;

    @GameTest
    public void columnsReadDepth(TestContext ctx) {
        BlockView view = new Columns();
        BlockPos.Mutable top = new BlockPos.Mutable(0, POND_TOP, 0);
        float pond = WaterColumns.depthBelow(view, top, view.getFluidState(top));
        ctx.assertTrue(Math.abs(pond - (POND_TOP - POND_BOTTOM + SOURCE_HEIGHT)) < 1e-4f, "pond depth " + pond);
        ctx.assertTrue(top.getY() == POND_TOP, "cursor put back");
        BlockPos.Mutable deepTop = new BlockPos.Mutable(1, DEEP_TOP, 0);
        float deep = WaterColumns.depthBelow(view, deepTop, view.getFluidState(deepTop));
        ctx.assertTrue(Math.abs(deep - (WaterColumns.RANGE - 1 + SOURCE_HEIGHT)) < 1e-4f, "deep water caps, " + deep);
        ctx.assertTrue(WaterSurfaceCode.depthCode(deep) == 15, "deep water saturates the code");
        ctx.assertTrue(WaterColumns.surfaceAbove(view, new BlockPos(0, POND_BOTTOM - 1, 0)) == POND_TOP, "pond bed sees its surface");
        ctx.assertTrue(WaterColumns.surfaceAbove(view, new BlockPos(0, POND_TOP - 1, 0)) == POND_TOP, "a block just under the top");
        ctx.assertTrue(WaterColumns.surfaceAbove(view, new BlockPos(0, POND_TOP, 0)) == WaterColumns.NO_SURFACE, "dry above the top");
        ctx.assertTrue(WaterColumns.surfaceAbove(view, new BlockPos(1, -1, 0)) == WaterColumns.NO_SURFACE, "a surface out of depth range");
        ctx.assertTrue(WaterColumns.surfaceAbove(view, new BlockPos(1, DEEP_TOP - WaterColumns.RANGE, 0)) == DEEP_TOP, "the last block in range");
        ctx.complete();
    }

    private static final class Columns implements BlockView {
        private static boolean water(BlockPos p) {
            if (p.getZ() != 0) return false;
            if (p.getX() == 0) return p.getY() >= POND_BOTTOM && p.getY() <= POND_TOP;
            return p.getX() == 1 && p.getY() >= 0 && p.getY() <= DEEP_TOP;
        }

        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return null;
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return water(pos) ? Blocks.WATER.getDefaultState() : Blocks.STONE.getDefaultState();
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return water(pos) ? Fluids.WATER.getDefaultState() : Fluids.EMPTY.getDefaultState();
        }

        @Override
        public int getHeight() {
            return 384;
        }

        @Override
        public int getBottomY() {
            return -64;
        }
    }

    private static final int TILE = 256;

    @GameTest
    public void rippleTileIsSeamless(TestContext ctx) {
        byte[] tile = WaterRipples.build(TILE, WaterRipples.SEED);
        ctx.assertTrue(Arrays.equals(tile, WaterRipples.build(TILE, WaterRipples.SEED)), "the same tile every build");
        for (int channel = 0; channel < 4; channel++) {
            int inside = 0, across = 0;
            for (int y = 0; y < TILE; y++) {
                for (int x = 1; x < TILE; x++) {
                    inside = Math.max(inside, Math.abs(texel(tile, x, y, channel) - texel(tile, x - 1, y, channel)));
                    inside = Math.max(inside, Math.abs(texel(tile, y, x, channel) - texel(tile, y, x - 1, channel)));
                }
                across = Math.max(across, Math.abs(texel(tile, 0, y, channel) - texel(tile, TILE - 1, y, channel)));
                across = Math.max(across, Math.abs(texel(tile, y, 0, channel) - texel(tile, y, TILE - 1, channel)));
            }
            ctx.assertTrue(across <= inside + 2, "channel " + channel + " steps " + across + " across the wrap, " + inside + " inside");
        }
        ctx.complete();
    }

    @GameTest
    public void rippleSlopeIsBounded(TestContext ctx) {
        byte[] tile = WaterRipples.build(TILE, WaterRipples.SEED);
        double max = 0, sumX = 0, sumY = 0;
        for (int y = 0; y < TILE; y++) {
            for (int x = 0; x < TILE; x++) {
                double sx = texel(tile, x, y, 0) / 255.0 * 2 - 1, sy = texel(tile, x, y, 1) / 255.0 * 2 - 1;
                max = Math.max(max, Math.sqrt(sx * sx + sy * sy));
                sumX += sx;
                sumY += sy;
            }
        }
        double n = TILE * TILE;
        ctx.assertTrue(max <= 1.0 + 2.0 / 255 && max >= 0.97, "steepest slope " + max);
        ctx.assertTrue(Math.abs(sumX / n) < 0.02 && Math.abs(sumY / n) < 0.02, "slope mean " + sumX / n + ", " + sumY / n);
        ctx.complete();
    }

    private static int texel(byte[] tile, int x, int y, int channel) {
        return tile[(x + y * TILE) * 4 + channel] & 255;
    }

    private static int stored(int b) {
        return WaterSurfaceCode.vanillaByte(WaterSurfaceCode.toNormal(b));
    }

    private static void check(TestContext ctx, float x, float y, float z) {
        int bx = WaterSurfaceCode.vanillaByte(x), by = WaterSurfaceCode.vanillaByte(y), bz = WaterSurfaceCode.vanillaByte(z);
        if (WaterSurfaceCode.isPayload(bx, by, bz))
            ctx.throwGameTestException("normal " + x + "," + y + "," + z + " (bytes " + bx + "," + by + "," + bz + ") reads as water");
    }

    private static float[] rotate(float[] n, int axis, float a) {
        float c = (float) Math.cos(a), s = (float) Math.sin(a);
        return switch (axis) {
            case 0 -> new float[]{n[0], n[1] * c - n[2] * s, n[1] * s + n[2] * c};
            case 1 -> new float[]{n[0] * c + n[2] * s, n[1], -n[0] * s + n[2] * c};
            default -> new float[]{n[0] * c - n[1] * s, n[0] * s + n[1] * c, n[2]};
        };
    }
}

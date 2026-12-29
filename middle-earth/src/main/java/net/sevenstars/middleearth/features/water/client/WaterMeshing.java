package net.sevenstars.middleearth.features.water.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.fluid.FluidState;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockRenderView;
import net.minecraft.world.BlockView;
import net.sevenstars.middleearth.client.settings.MeOptions;
import net.sevenstars.middleearth.features.water.RiverFlow;
import net.sevenstars.middleearth.features.water.WaterColumns;
import net.sevenstars.middleearth.features.water.WaterSurfaceCode;

import java.lang.ref.WeakReference;
import java.util.Arrays;

/**
 * What each water vertex tells the terrain shader about its water (WaterSurfaceCode), worked out while a chunk section
 * is meshed, on the builder thread. Flow is the full velocity the flowing texture and the push on swimmers use, and depth
 * the water standing under the surface (up to 16 blocks); both are averaged over the columns that share the vertex's
 * corner, a dry column counting as depth 0, so they turn smoothly from block to block and shallows fade out at every
 * shore. The sea bit and the frost level belong to the block itself.
 * Each builder thread keeps a table of the section's columns and their one-block border (flow and depth at a level,
 * sea), reset for every new section build. A change under water re-meshes the surface it shows through (dirtySurface).
 */
@Environment(EnvType.CLIENT)
public final class WaterMeshing {
    /** vertexCode's answer for a vertex that carries no payload: vanilla's normal stays. */
    public static final int NONE = Integer.MIN_VALUE;

    private static final int SIDE = 18, CELLS = SIDE * SIDE;
    private static final int EMPTY = Integer.MIN_VALUE;
    private static final byte SEA_UNKNOWN = -1;
    /** dirtySurface's answer when no surface needs re-meshing. */
    public static final int NO_SURFACE = WaterColumns.NO_SURFACE;

    private static final class Table {
        WeakReference<BlockRenderView> view = new WeakReference<>(null);
        int baseX, baseZ;
        final int[] levelAt = new int[CELLS];
        final boolean[] water = new boolean[CELLS];
        final float[] flowX = new float[CELLS];
        final float[] flowZ = new float[CELLS];
        final float[] depth = new float[CELLS];
        final byte[] sea = new byte[CELLS];
        final BlockPos.Mutable cursor = new BlockPos.Mutable();
        // the block being meshed
        boolean active;
        int y;
        boolean blockSea;
        int frost;
    }

    private static final ThreadLocal<Table> TABLE = ThreadLocal.withInitial(Table::new);

    private WaterMeshing() {
    }

    /** Called as vanilla starts meshing a fluid block. */
    public static void begin(BlockRenderView world, BlockPos pos, FluidState fluid) {
        Table t = TABLE.get();
        t.active = WaterLook.meshing() && RiverFlow.clientInMiddleEarth && fluid.isIn(FluidTags.WATER);
        if (!t.active) return;
        bind(t, world, pos);
        t.y = pos.getY();
        t.blockSea = sea(t, pos.getX(), pos.getZ());
        t.frost = WaterFrost.level(WaterFrost.rim(world, pos, fluid));
    }

    public static void end() {
        TABLE.get().active = false;
    }

    /** Whether a column's water is sea, cached for the section being meshed (FluidRendererFlowMixin asks too). */
    public static boolean seaAt(BlockRenderView world, BlockPos pos) {
        Table t = TABLE.get();
        bind(t, world, pos);
        return sea(t, pos.getX(), pos.getZ());
    }

    /**
     * The payload for a vertex at section-local (x, z), packed as three bytes (x | y << 8 | z << 16, each signed), or
     * NONE when this block carries none.
     */
    public static int vertexCode(float localX, float localZ) {
        Table t = TABLE.get();
        if (!t.active) return NONE;
        int cx = t.baseX + Math.round(localX), cz = t.baseZ + Math.round(localZ);
        float fx = 0, fz = 0, depth = 0;
        int wet = 0, all = 0;
        for (int k = 0; k < 4; k++) {
            int i = column(t, cx - 1 + (k & 1), cz - 1 + (k >> 1));
            if (i < 0) continue;
            all++;
            if (!t.water[i]) continue;
            fx += t.flowX[i];
            fz += t.flowZ[i];
            depth += t.depth[i];
            wet++;
        }
        if (wet > 0) {
            fx /= wet;
            fz /= wet;
            depth /= all;
        }
        int bx = WaterSurfaceCode.flowByte(fx), bz = WaterSurfaceCode.flowByte(fz);
        int by = WaterSurfaceCode.yByte(WaterSurfaceCode.depthCode(depth), t.blockSea, t.frost);
        return (bx & 255) | (by & 255) << 8 | (bz & 255) << 16;
    }

    public static float normalX(int code) {
        return WaterSurfaceCode.toNormal((byte) code);
    }

    public static float normalY(int code) {
        return WaterSurfaceCode.toNormal((byte) (code >> 8));
    }

    public static float normalZ(int code) {
        return WaterSurfaceCode.toNormal((byte) (code >> 16));
    }

    // a new section build (a new chunk region) or a new section starts a fresh table
    private static void bind(Table t, BlockRenderView world, BlockPos pos) {
        int bx = pos.getX() & ~15, bz = pos.getZ() & ~15;
        if (t.view.get() == world && t.baseX == bx && t.baseZ == bz) return;
        t.view = new WeakReference<>(world);
        t.baseX = bx;
        t.baseZ = bz;
        Arrays.fill(t.levelAt, EMPTY);
        Arrays.fill(t.sea, SEA_UNKNOWN);
    }

    private static int index(Table t, int x, int z) {
        int ix = x - t.baseX + 1, iz = z - t.baseZ + 1;
        return ix < 0 || iz < 0 || ix >= SIDE || iz >= SIDE ? -1 : ix + iz * SIDE;
    }

    private static boolean sea(Table t, int x, int z) {
        int i = index(t, x, z);
        if (i < 0) return RiverFlow.seaWater(x, z);
        if (t.sea[i] == SEA_UNKNOWN) t.sea[i] = (byte) (RiverFlow.seaWater(x, z) ? 1 : 0);
        return t.sea[i] == 1;
    }

    // the column's water and flow at the meshed block's level, filled on first use
    private static int column(Table t, int x, int z) {
        int i = index(t, x, z);
        if (i < 0 || t.levelAt[i] == t.y) return i;
        BlockRenderView view = t.view.get();
        if (view == null) return -1;
        t.levelAt[i] = t.y;
        t.cursor.set(x, t.y, z);
        FluidState fluid = view.getFluidState(t.cursor);
        t.water[i] = fluid.isIn(FluidTags.WATER);
        if (t.water[i]) {
            Vec3d v = velocity(fluid, view, t.cursor);
            t.flowX[i] = (float) v.x;
            t.flowZ[i] = (float) v.z;
            t.depth[i] = WaterColumns.depthBelow(view, t.cursor, fluid);
        }
        return i;
    }

    /**
     * A block turning to or from water under a surface changes the depth that surface was meshed with: the surface's y,
     * when one stands within the depth range above pos in another section (vanilla re-meshes pos's own), or NO_SURFACE.
     * Render thread; at most RANGE + 1 reads, and none unless the block turned to or from water.
     */
    public static int dirtySurface(BlockView world, BlockPos pos, boolean wasWater, boolean isWater) {
        if (wasWater == isWater || !WaterLook.meshing()) return NO_SURFACE;
        int surface = WaterColumns.surfaceAbove(world, pos);
        return surface == NO_SURFACE || surface >> 4 == pos.getY() >> 4 ? NO_SURFACE : surface;
    }

    // the same velocity FluidRendererFlowMixin lets vanilla draw the flowing texture with
    private static Vec3d velocity(FluidState fluid, BlockRenderView view, BlockPos pos) {
        if (MeOptions.riverFlowLook() > 0) return fluid.getVelocity(view, pos);
        RiverFlow.SKIP.set(true);
        try {
            return fluid.getVelocity(view, pos);
        } finally {
            RiverFlow.SKIP.set(false);
        }
    }
}

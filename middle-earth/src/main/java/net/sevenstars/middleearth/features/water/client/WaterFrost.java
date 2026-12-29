package net.sevenstars.middleearth.features.water.client;

import it.unimi.dsi.fastutil.HashCommon;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.fluid.FluidState;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.BlockRenderView;
import net.sevenstars.middleearth.common.weather.Climate;
import net.sevenstars.middleearth.features.water.ice.RiverIce;
import net.sevenstars.middleearth.features.water.ice.RiverIceBlocks;

import java.util.Arrays;

/**
 * The frost rim: surface water touching a bank or ice turns pale as the air nears that water's freezing limit. Worked
 * out once per water block while a chunk is meshed; the vertex tint (FluidRendererFrostMixin) and the water surface
 * payload (WaterMeshing) both read the same value, so the look and the tint agree.
 */
@Environment(EnvType.CLIENT)
public final class WaterFrost {
    /** The colour the rim pales towards, and how far at most. */
    public static final float[] TINT = {0.93f, 0.97f, 1.0f};
    public static final float MAX_RIM = 0.6f;

    private static final int TEMP_SLOTS = 16;

    private static final class Scratch {
        // the block last asked about, so the second caller for one block reuses the first one's answer
        BlockRenderView view;
        long pos = Long.MIN_VALUE;
        float rim;
        // a few recent (cell, kind, minute) temperatures, as neighbouring water blocks share their air
        final long[] keys = new long[TEMP_SLOTS];
        final float[] temps = new float[TEMP_SLOTS];
        final BlockPos.Mutable side = new BlockPos.Mutable();

        Scratch() {
            Arrays.fill(keys, Long.MIN_VALUE);
        }
    }

    private static final ThreadLocal<Scratch> SCRATCH = ThreadLocal.withInitial(Scratch::new);

    private WaterFrost() {
    }

    /** 0 (none) to MAX_RIM for a water block about to be meshed. */
    public static float rim(BlockRenderView world, BlockPos pos, FluidState fluid) {
        Scratch s = SCRATCH.get();
        long key = pos.asLong();
        if (s.view == world && s.pos == key) return s.rim;
        s.view = world;
        s.pos = key;
        s.rim = compute(s, world, pos, fluid);
        return s.rim;
    }

    /** Drops the last block's view reference once a block is done, so no chunk region outlives its build. */
    public static void release() {
        Scratch s = SCRATCH.get();
        s.view = null;
        s.pos = Long.MIN_VALUE;
    }

    /** The rim strength as one of the payload's frost levels (0..3). */
    public static int level(float rim) {
        return Math.clamp(Math.round(rim / MAX_RIM * 3f), 0, 3);
    }

    private static float compute(Scratch s, BlockRenderView world, BlockPos pos, FluidState fluid) {
        if (world.getFluidState(pos.up()).isIn(FluidTags.WATER)) return 0;
        int x = pos.getX(), z = pos.getZ();
        RiverIce.Water kind = fluid.isStill() ? RiverIce.classify(x, z) : RiverIce.Water.RAPIDS;
        if (kind == null) return 0;
        float near = (RiverIce.limit(kind) + RiverIce.FROST_RIM - temp(s, x, pos.getY(), z, kind)) / RiverIce.FROST_RIM;
        if (near <= 0) return 0;
        BlockPos.Mutable n = s.side;
        for (Direction d : Direction.Type.HORIZONTAL) {
            n.set(pos, d);
            BlockState side = world.getBlockState(n);
            boolean bank = !side.getFluidState().isIn(FluidTags.WATER) || side.isOf(RiverIceBlocks.SHEET_ICE);
            if (bank || world.getBlockState(n.move(Direction.UP)).isOf(RiverIceBlocks.ICE_PAN)) return MAX_RIM * Math.min(1, near);
        }
        return 0;
    }

    private static float temp(Scratch s, int x, int y, int z, RiverIce.Water kind) {
        long minute = Climate.clockTick() / 1200;
        long key = ((((long) (x >> 3) * 31 + (z >> 3)) * 31 + (y >> 3)) * 8 + kind.ordinal()) * 1_000_003L + minute;
        int slot = (int) (HashCommon.mix(key) & (TEMP_SLOTS - 1));
        if (s.keys[slot] != key) {
            s.keys[slot] = key;
            s.temps[slot] = RiverIce.waterTemp(x + 0.5, y, z + 0.5, kind, Climate.clockTick(), Climate.clockTimeOfDay(), false);
        }
        return s.temps[slot];
    }
}

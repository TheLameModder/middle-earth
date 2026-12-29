package net.sevenstars.middleearth.features.water;

import net.minecraft.fluid.FluidState;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockView;

/**
 * Reads down and up a column of water within the depth range the water payload carries (WaterSurfaceCode.MAX_DEPTH):
 * how deep the water stands under a block, and which surface above a block would see a change to it. Both work on any
 * block view (a chunk region on a builder thread, the client world on the render thread) and read at most RANGE + 1 blocks.
 */
public final class WaterColumns {
    /** surfaceAbove's answer when no surface within range stands over the block. */
    public static final int NO_SURFACE = Integer.MIN_VALUE;
    /** Blocks read down from a surface, or up to one: the depth the payload saturates at. */
    public static final int RANGE = (int) WaterSurfaceCode.MAX_DEPTH;

    private WaterColumns() {
    }

    /**
     * Depth in blocks from the top of the water at cursor down to the first block that isn't water, capped at RANGE.
     * The cursor is moved while reading and put back.
     */
    public static float depthBelow(BlockView view, BlockPos.Mutable cursor, FluidState top) {
        float height = top.getHeight(view, cursor);
        int y = cursor.getY(), blocks = 1;
        while (blocks < RANGE) {
            cursor.setY(y - blocks);
            if (!view.getFluidState(cursor).isIn(FluidTags.WATER)) break;
            blocks++;
        }
        cursor.setY(y);
        return blocks - 1 + height;
    }

    /**
     * The y of the topmost water block of the column standing directly on pos, when that top is within RANGE
     * blocks above it (so its depth reaches pos), or NO_SURFACE.
     */
    public static int surfaceAbove(BlockView view, BlockPos pos) {
        BlockPos.Mutable p = new BlockPos.Mutable(pos.getX(), pos.getY() + 1, pos.getZ());
        if (!view.getFluidState(p).isIn(FluidTags.WATER)) return NO_SURFACE;
        for (int k = 1; k <= RANGE; k++) {
            p.setY(pos.getY() + k + 1);
            if (!view.getFluidState(p).isIn(FluidTags.WATER)) return pos.getY() + k;
        }
        return NO_SURFACE;
    }
}

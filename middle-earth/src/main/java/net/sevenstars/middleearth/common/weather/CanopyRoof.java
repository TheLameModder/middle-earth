package net.sevenstars.middleearth.common.weather;

import net.minecraft.block.BlockState;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockView;

/**
 * The roof of a column as the sky sees it: the highest block that stops movement, with the leaves of a wood and any
 * water looked through, since neither a canopy nor a lake overhead is a cave roof. Starts from the motion-blocking
 * height, which counts both and is the height a client holds.
 */
public final class CanopyRoof {
    private CanopyRoof() {
    }

    /**
     * The y just above the highest non-leaf block that blocks movement, looking down from {@code top}
     * (the motion-blocking height) to {@code bottom}; {@code bottom} when only leaves, water and air lie between. The walk
     * ends at the first roof block, so under rock it is one read and only a canopy costs more. {@code pos} is scratch.
     */
    public static int roof(BlockView view, int x, int z, int top, int bottom, BlockPos.Mutable pos) {
        for (int y = top - 1; y >= bottom; y--) {
            BlockState state = view.getBlockState(pos.set(x, y, z));
            if (state.isIn(BlockTags.LEAVES)) continue;
            if (state.blocksMovement()) return y + 1;
        }
        return bottom;
    }
}

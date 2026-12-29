package net.sevenstars.middleearth.block.special.doors;

import net.minecraft.block.Block;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.sevenstars.middleearth.block.special.LargeDoorBlock;

/** A large door whose leaf is half a block deep, like a vertical slab; drawn with the thick_large_door models. */
public class LargeThickDoorBlock extends LargeDoorBlock {
    private static final VoxelShape THICK_NORTH = Block.createCuboidShape(0, 0, 0, 16, 16, 8);
    private static final VoxelShape THICK_SOUTH = Block.createCuboidShape(0, 0, 8, 16, 16, 16);
    private static final VoxelShape THICK_EAST = Block.createCuboidShape(8, 0, 0, 16, 16, 16);
    private static final VoxelShape THICK_WEST = Block.createCuboidShape(0, 0, 0, 8, 16, 16);

    public LargeThickDoorBlock(Settings settings) {
        super(settings);
    }

    @Override
    protected VoxelShape shapeAgainst(Direction side) {
        return switch (side) {
            case NORTH -> THICK_NORTH;
            case EAST -> THICK_EAST;
            case WEST -> THICK_WEST;
            default -> THICK_SOUTH;
        };
    }
}

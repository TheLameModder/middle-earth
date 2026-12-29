package net.sevenstars.middleearth.block.special.lapidarytable;

import net.minecraft.block.Block;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;

/** Outline shapes for the lapidary tables, drawn facing north in pixels and turned for each facing. */
final class LapidaryShapes {
    private LapidaryShapes() {
    }

    /** One shape per horizontal quarter turn, indexed by {@link Direction#getHorizontalQuarterTurns()}. */
    static VoxelShape[] byFacing(double[][] boxes) {
        VoxelShape[] shapes = new VoxelShape[4];
        for (Direction facing : Direction.Type.HORIZONTAL) {
            shapes[facing.getHorizontalQuarterTurns()] = turned(boxes, facing);
        }
        return shapes;
    }

    private static VoxelShape turned(double[][] boxes, Direction facing) {
        VoxelShape shape = VoxelShapes.empty();
        for (double[] b : boxes) {
            double x0 = b[0], z0 = b[2], x1 = b[3], z1 = b[5];
            double[] r = switch (facing) {
                case EAST -> new double[] {16 - z1, x0, 16 - z0, x1};
                case SOUTH -> new double[] {16 - x1, 16 - z1, 16 - x0, 16 - z0};
                case WEST -> new double[] {z0, 16 - x1, z1, 16 - x0};
                default -> new double[] {x0, z0, x1, z1};
            };
            shape = VoxelShapes.union(shape, Block.createCuboidShape(r[0], b[1], r[1], r[2], b[4], r[3]));
        }
        return shape;
    }
}

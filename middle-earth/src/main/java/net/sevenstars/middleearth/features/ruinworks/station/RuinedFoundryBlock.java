package net.sevenstars.middleearth.features.ruinworks.station;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.EnumProperty;
import net.minecraft.text.Text;
import net.minecraft.util.StringIdentifiable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * A ruined foundry, laid out cell for cell like the working one so the swap lands on the same blocks: the hearth
 * (the anchor) with the hoist above it, the flue and the casting bench in a row toward the bench side. Cracked, the
 * hoist has fallen, so its two cells are empty, and the flue is broken off; patching rebuilds the hoist, which needs
 * those two cells clear.
 * <p>
 * Model frame, as the working foundry's: front to the south, x from the hearth toward the bench, in pixels.
 */
public class RuinedFoundryBlock extends RuinBlock {
    /** The five cells, as offsets along the row and up from the hearth. */
    public enum Cell implements StringIdentifiable {
        HEARTH("hearth", 0, 0),
        HOIST_LOW("hoist_low", 0, 1),
        HOIST_HIGH("hoist_high", 0, 2),
        FLUE("flue", 1, 0),
        BENCH("bench", 2, 0);

        private final String name;
        final int along, up;

        Cell(String name, int along, int up) {
            this.name = name;
            this.along = along;
            this.up = up;
        }

        @Override
        public String asString() {
            return name;
        }

        boolean isHoist() {
            return this == HOIST_LOW || this == HOIST_HIGH;
        }
    }

    public static final EnumProperty<Cell> CELL = EnumProperty.of("cell", Cell.class);
    public static final String NO_ROOM_KEY = "message.middle-earth.ruin_station.hoist_blocked";

    private static final double BROKEN_FLUE = 10;
    private static final Map<Cell, Map<Direction, VoxelShape>> OUTLINES = new EnumMap<>(Cell.class);
    private static final Map<Cell, Map<Direction, VoxelShape>> COLLISIONS = new EnumMap<>(Cell.class);
    private static final Map<Direction, VoxelShape> BROKEN_FLUES = new EnumMap<>(Direction.class);

    static {
        for (Cell cell : Cell.values()) {
            Map<Direction, VoxelShape> outline = new EnumMap<>(Direction.class), collision = new EnumMap<>(Direction.class);
            for (Direction facing : Direction.Type.HORIZONTAL) {
                switch (cell) {
                    case HEARTH -> {
                        outline.put(facing, VoxelShapes.fullCube());
                        collision.put(facing, VoxelShapes.fullCube());
                    }
                    case HOIST_LOW, HOIST_HIGH -> {
                        outline.put(facing, shape(facing, new double[]{1, 0, 0, 15, 16, 16}));
                        collision.put(facing, shape(facing, new double[]{7, 0, 0, 9, 16, 2}, new double[]{7, 0, 14, 9, 16, 16}));
                    }
                    case FLUE -> {
                        VoxelShape s = shape(facing, new double[]{0, 0, 0, 8, 16, 16}, new double[]{8, 0, 0, 16, 11, 16});
                        outline.put(facing, s);
                        collision.put(facing, s);
                    }
                    case BENCH -> {
                        VoxelShape s = shape(facing, new double[]{0, 0, 0, 8, 11, 16});
                        outline.put(facing, s);
                        collision.put(facing, s);
                    }
                }
            }
            OUTLINES.put(cell, outline);
            COLLISIONS.put(cell, collision);
        }
        for (Direction facing : Direction.Type.HORIZONTAL) {
            BROKEN_FLUES.put(facing, shape(facing, new double[]{0, 0, 0, 16, BROKEN_FLUE, 16}));
        }
    }

    public RuinedFoundryBlock(Settings settings) {
        super(settings);
        setDefaultState(getStateManager().getDefaultState().with(FACING, Direction.SOUTH).with(STAGE, RuinStage.CRACKED)
            .with(CELL, Cell.HEARTH));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(FACING, STAGE, CELL);
    }

    /** The row's direction in the world: the model's +x, toward the bench. */
    private static Direction along(Direction facing) {
        return facing.rotateYCounterclockwise();
    }

    private static BlockPos cellPos(BlockPos hearth, Direction facing, Cell cell) {
        return hearth.offset(along(facing), cell.along).up(cell.up);
    }

    @Override
    protected BlockPos anchor(BlockPos pos, BlockState state) {
        Cell cell = state.get(CELL);
        return pos.offset(along(state.get(FACING)), -cell.along).down(cell.up);
    }

    @Override
    protected List<BlockPos> cells(BlockPos anchor, Direction facing, RuinStage stage) {
        List<BlockPos> cells = new ArrayList<>(Cell.values().length);
        for (Cell cell : Cell.values()) {
            if (stage == RuinStage.PATCHED || !cell.isHoist()) cells.add(cellPos(anchor, facing, cell));
        }
        return cells;
    }

    @Override
    protected BlockState cellState(BlockState anchorState, BlockPos anchor, BlockPos cell, RuinStage stage) {
        Direction facing = anchorState.get(FACING);
        for (Cell each : Cell.values()) {
            if (cellPos(anchor, facing, each).equals(cell)) return anchorState.with(STAGE, stage).with(CELL, each);
        }
        throw new IllegalArgumentException(cell + " is not a cell of the foundry at " + anchor);
    }

    @Override
    protected boolean roomFor(World world, BlockPos anchor, BlockState anchorState) {
        if (anchorState.get(STAGE) != RuinStage.CRACKED) return true;
        Direction facing = anchorState.get(FACING);
        return world.getBlockState(cellPos(anchor, facing, Cell.HOIST_LOW)).isReplaceable()
            && world.getBlockState(cellPos(anchor, facing, Cell.HOIST_HIGH)).isReplaceable();
    }

    @Override
    protected Text noRoom() {
        return Text.translatable(NO_ROOM_KEY);
    }

    @Override
    protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return brokenFlue(state) ? BROKEN_FLUES.get(state.get(FACING)) : OUTLINES.get(state.get(CELL)).get(state.get(FACING));
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return brokenFlue(state) ? BROKEN_FLUES.get(state.get(FACING)) : COLLISIONS.get(state.get(CELL)).get(state.get(FACING));
    }

    private static boolean brokenFlue(BlockState state) {
        return state.get(CELL) == Cell.FLUE && state.get(STAGE) == RuinStage.CRACKED;
    }

    /** Boxes in the model frame, turned about the block centre to face the way the foundry does. */
    private static VoxelShape shape(Direction facing, double[]... boxes) {
        VoxelShape out = VoxelShapes.empty();
        double turn = -Math.toRadians(yRotation(facing)), cos = Math.cos(turn), sin = Math.sin(turn);
        for (double[] b : boxes) {
            double minX = Double.MAX_VALUE, minZ = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
            for (double x : new double[]{b[0], b[3]}) {
                for (double z : new double[]{b[2], b[5]}) {
                    double dx = x - 8, dz = z - 8;
                    double rx = 8 + dx * cos + dz * sin, rz = 8 - dx * sin + dz * cos;
                    minX = Math.min(minX, rx); maxX = Math.max(maxX, rx);
                    minZ = Math.min(minZ, rz); maxZ = Math.max(maxZ, rz);
                }
            }
            out = VoxelShapes.union(out, Block.createCuboidShape(Math.round(minX), b[1], Math.round(minZ),
                Math.round(maxX), b[4], Math.round(maxZ)));
        }
        return out;
    }

    /** The blockstate's y turn of a model authored facing south. */
    private static int yRotation(Direction facing) {
        return switch (facing) {
            case WEST -> 90;
            case NORTH -> 180;
            case EAST -> 270;
            default -> 0;
        };
    }
}

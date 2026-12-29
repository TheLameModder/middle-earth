package net.sevenstars.middleearth.block.special.statues;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.Waterloggable;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.BlockStateComponent;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.fluid.FluidState;
import net.minecraft.fluid.Fluids;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.EnumProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.ActionResult;
import net.minecraft.util.BlockMirror;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldEvents;
import net.minecraft.world.WorldView;
import net.minecraft.world.tick.ScheduledTickView;

/**
 * A two-block statue that can be worn down and weathered in place. Its condition goes from intact to cracked to
 * ruined (head knocked to the ground) to broken (a one-block stump), one chisel stroke at a time; aged and mossy are
 * surface finishes on top of any condition. The tools that do this are in {@link StatueWork}; which statues take
 * them is the {@code middle-earth:chiselable_statues} block tag. A statue's state travels with its item as a block
 * state component, so a mossy, ruined statue places back mossy and ruined.
 */
public class StatueBlock extends Block implements Waterloggable {
    public static final EnumProperty<Direction> HORIZONTAL_FACING = Properties.HORIZONTAL_FACING;
    public static final EnumProperty<DoubleBlockHalf> HALF = Properties.DOUBLE_BLOCK_HALF;
    public static final BooleanProperty WATERLOGGED = Properties.WATERLOGGED;
    public static final EnumProperty<StatueCondition> CONDITION = EnumProperty.of("condition", StatueCondition.class);
    public static final BooleanProperty AGED = BooleanProperty.of("aged");
    public static final BooleanProperty MOSSY = BooleanProperty.of("mossy");

    private static final VoxelShape STANDING_SHAPE = Block.createCuboidShape(3, 0, 3, 13, 16, 13);
    private static final VoxelShape STUMP_SHAPE = Block.createCuboidShape(2, 0, 2, 14, 13, 14);

    public StatueBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState().with(HORIZONTAL_FACING, Direction.NORTH).with(HALF, DoubleBlockHalf.LOWER)
                .with(WATERLOGGED, false).with(CONDITION, StatueCondition.INTACT).with(AGED, false).with(MOSSY, false));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(HORIZONTAL_FACING, HALF, WATERLOGGED, CONDITION, AGED, MOSSY);
    }

    public static boolean isStump(BlockState state) {
        return !state.get(CONDITION).hasUpperHalf();
    }

    /** The condition a statue stack places as; vanilla applies the rest of the stack's block state after placing. */
    private static StatueCondition conditionOf(ItemStack stack) {
        StatueCondition condition = stack.getOrDefault(DataComponentTypes.BLOCK_STATE, BlockStateComponent.DEFAULT).getValue(CONDITION);
        return condition == null ? StatueCondition.INTACT : condition;
    }

    @Override
    public BlockState getPlacementState(ItemPlacementContext ctx) {
        BlockPos pos = ctx.getBlockPos();
        World world = ctx.getWorld();
        boolean roomAbove = pos.getY() < world.getTopYInclusive() - 1 && world.getBlockState(pos.up()).canReplace(ctx);
        if (conditionOf(ctx.getStack()).hasUpperHalf() && !roomAbove) return null;
        return getDefaultState().with(HORIZONTAL_FACING, ctx.getHorizontalPlayerFacing().getOpposite())
                .with(WATERLOGGED, world.getBlockState(pos).isOf(Blocks.WATER));
    }

    @Override
    public void onPlaced(World world, BlockPos pos, BlockState state, LivingEntity placer, ItemStack itemStack) {
        if (isStump(state)) return;
        world.setBlockState(pos.up(), state.with(HALF, DoubleBlockHalf.UPPER)
                .with(WATERLOGGED, world.getBlockState(pos.up()).isOf(Blocks.WATER)), Block.NOTIFY_ALL);
    }

    @Override
    protected ActionResult onUseWithItem(ItemStack stack, BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
        StatueWork work = StatueWork.matching(stack, state);
        if (work == null || !player.canModifyBlocks()) return ActionResult.PASS_TO_DEFAULT_BLOCK_ACTION;
        if (world instanceof ServerWorld server) {
            if (!player.canModifyAt(server, pos)) return ActionResult.PASS_TO_DEFAULT_BLOCK_ACTION;
            if (!rework(server, pos, state, work)) return ActionResult.PASS_TO_DEFAULT_BLOCK_ACTION;
            work.spend(stack, player, hand);
            work.playSound(server, pos, state);
        }
        return ActionResult.SUCCESS;
    }

    /**
     * Applies one tool's change to both halves; a stroke that leaves a stump takes the upper half away, dropping
     * nothing. An upper half with no lower half under it (left by a command or a template) changes alone if it is a
     * stump and is otherwise left as it is, so the block below is never written over. Returns whether anything changed.
     */
    private boolean rework(ServerWorld world, BlockPos pos, BlockState clicked, StatueWork work) {
        if (clicked.get(HALF) == DoubleBlockHalf.UPPER) {
            BlockState below = world.getBlockState(pos.down());
            if (!below.isOf(this) || below.get(HALF) != DoubleBlockHalf.LOWER) {
                if (!isStump(clicked)) return false;
                world.setBlockState(pos, work.change(clicked), Block.NOTIFY_ALL);
                return true;
            }
        }
        BlockPos lowerPos = clicked.get(HALF) == DoubleBlockHalf.UPPER ? pos.down() : pos;
        BlockState changed = work.change(world.getBlockState(lowerPos));
        world.setBlockState(lowerPos, changed, Block.NOTIFY_ALL);

        BlockPos upperPos = lowerPos.up();
        BlockState upper = world.getBlockState(upperPos);
        if (!upper.isOf(this) || upper.get(HALF) != DoubleBlockHalf.UPPER) return true;
        if (isStump(changed)) {
            BlockState left = upper.get(WATERLOGGED) ? Blocks.WATER.getDefaultState() : Blocks.AIR.getDefaultState();
            world.setBlockState(upperPos, left, Block.NOTIFY_ALL | Block.SKIP_DROPS);
            world.syncWorldEvent(WorldEvents.BLOCK_BROKEN, upperPos, Block.getRawIdFromState(upper));
        } else {
            world.setBlockState(upperPos, changed.with(HALF, DoubleBlockHalf.UPPER).with(WATERLOGGED, upper.get(WATERLOGGED)), Block.NOTIFY_ALL);
        }
        return true;
    }

    @Override
    public FluidState getFluidState(BlockState state) {
        return state.get(WATERLOGGED) ? Fluids.WATER.getStill(false) : super.getFluidState(state);
    }

    @Override
    protected BlockState getStateForNeighborUpdate(BlockState state, WorldView world, ScheduledTickView tickView, BlockPos pos, Direction direction, BlockPos neighborPos, BlockState neighborState, Random random) {
        if (state.get(WATERLOGGED)) {
            tickView.scheduleFluidTick(pos, Fluids.WATER, Fluids.WATER.getTickRate(world));
        }
        DoubleBlockHalf half = state.get(HALF);
        if (isStump(state)) {
            // a stump stands on its own; an upper half can never be a stump
            if (half == DoubleBlockHalf.UPPER) return Blocks.AIR.getDefaultState();
        } else if (direction.getAxis() == Direction.Axis.Y && half == DoubleBlockHalf.LOWER == (direction == Direction.UP)
                && (!neighborState.isOf(this) || neighborState.get(HALF) == half)) {
            return Blocks.AIR.getDefaultState();
        }
        if (half == DoubleBlockHalf.LOWER && direction == Direction.DOWN && !state.canPlaceAt(world, pos)) {
            return Blocks.AIR.getDefaultState();
        }
        return super.getStateForNeighborUpdate(state, world, tickView, pos, direction, neighborPos, neighborState, random);
    }

    @Override
    public BlockState rotate(BlockState state, BlockRotation rotation) {
        return state.with(HORIZONTAL_FACING, rotation.rotate(state.get(HORIZONTAL_FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, BlockMirror mirror) {
        Direction direction = state.get(HORIZONTAL_FACING);
        switch (mirror) {
            case LEFT_RIGHT -> {
                if (direction.getAxis() != Direction.Axis.Z) break;
                return state.rotate(BlockRotation.CLOCKWISE_180);
            }
            case FRONT_BACK -> {
                if (direction.getAxis() != Direction.Axis.X) break;
                return state.rotate(BlockRotation.CLOCKWISE_180);
            }
        }
        return super.mirror(state, mirror);
    }

    // in creative, or without the right tool, the other half goes without dropping, so a statue drops once at most
    @Override
    public BlockState onBreak(World world, BlockPos pos, BlockState state, PlayerEntity player) {
        if (!world.isClient() && !isStump(state) && (player.isCreative() || !player.canHarvest(state))) {
            BlockPos otherPos = state.get(HALF) == DoubleBlockHalf.UPPER ? pos.down() : pos.up();
            DoubleBlockHalf otherHalf = state.get(HALF) == DoubleBlockHalf.UPPER ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER;
            BlockState other = world.getBlockState(otherPos);
            if (other.isOf(state.getBlock()) && other.get(HALF) == otherHalf) {
                BlockState left = other.getFluidState().isOf(Fluids.WATER) ? Blocks.WATER.getDefaultState() : Blocks.AIR.getDefaultState();
                world.setBlockState(otherPos, left, Block.NOTIFY_ALL | Block.SKIP_DROPS);
                world.syncWorldEvent(player, WorldEvents.BLOCK_BROKEN, otherPos, Block.getRawIdFromState(other));
            }
        }
        return super.onBreak(world, pos, state, player);
    }

    @Override
    protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return isStump(state) ? STUMP_SHAPE : STANDING_SHAPE;
    }
}

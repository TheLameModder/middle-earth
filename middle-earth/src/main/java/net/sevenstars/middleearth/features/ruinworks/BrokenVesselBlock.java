package net.sevenstars.middleearth.features.ruinworks;

import com.mojang.serialization.MapCodec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.Waterloggable;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.fluid.FluidState;
import net.minecraft.fluid.Fluids;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.IntProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;
import net.minecraft.world.event.GameEvent;
import net.minecraft.world.tick.ScheduledTickView;
import net.sevenstars.middleearth.block.special.pots.MendedPotBlock;

import java.util.Optional;

/**
 * A vessel lying broken in a ruin, holding some of its shards. Using one of its culture's shards on it sets that shard
 * back; the last one turns it into the whole vessel, with mend lines. It breaks by hand and always drops itself with
 * its count kept, so a pot can be carried home and finished there, or in the crafting grid. How many shards make it
 * whole is fixed with the block, since its stage models are drawn for that count; which shard mends it and what it
 * becomes come from its {@link RuinVessel} data.
 */
public class BrokenVesselBlock extends Block implements Waterloggable {
    /** The most shards any vessel needs. */
    public static final int MAX_SHARDS = 12;
    public static final IntProperty SHARDS = IntProperty.of("shards", 1, MAX_SHARDS - 1);
    public static final BooleanProperty WATERLOGGED = Properties.WATERLOGGED;
    // outlines for the base, the lower half and the nearly whole vessel
    private static final VoxelShape[] STAGE_SHAPES = {Block.createCuboidShape(3, 0, 3, 13, 5, 13),
        Block.createCuboidShape(3, 0, 3, 13, 9, 13), Block.createCuboidShape(3, 0, 3, 13, 13, 13)};
    private static final float INSERT_VOLUME = 1.0F, INSERT_PITCH = 0.9F;
    private final int whole;
    private final MapCodec<BrokenVesselBlock> codec;

    public BrokenVesselBlock(Settings settings, int whole) {
        super(settings);
        if (whole < Mending.MIN_WHOLE || whole > MAX_SHARDS) throw new IllegalArgumentException("a vessel needs 2 to 12 shards, not " + whole);
        this.whole = whole;
        this.codec = createCodec(s -> new BrokenVesselBlock(s, whole));
        setDefaultState(getDefaultState().with(SHARDS, 1).with(WATERLOGGED, false));
    }

    /** How many shards make this vessel whole. */
    public int whole() {
        return whole;
    }

    @Override
    protected MapCodec<? extends Block> getCodec() {
        return codec;
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(SHARDS, WATERLOGGED);
    }

    @Override
    public BlockState getPlacementState(ItemPlacementContext ctx) {
        return getDefaultState().with(WATERLOGGED, ctx.getWorld().getFluidState(ctx.getBlockPos()).isOf(Fluids.WATER));
    }

    /** Sets one of the vessel's own shards back in; anything else falls through to the default use. */
    @Override
    protected ActionResult onUseWithItem(ItemStack stack, BlockState state, World world, BlockPos pos, PlayerEntity player,
                                         Hand hand, BlockHitResult hit) {
        Optional<RuinVessel> vessel = RuinVessel.ofBroken(world.getRegistryManager(), this);
        if (vessel.isEmpty() || !stack.isOf(vessel.get().shard())) return ActionResult.PASS_TO_DEFAULT_BLOCK_ACTION;
        if (world.isClient()) return ActionResult.SUCCESS;
        int held = state.get(SHARDS);
        if (held >= whole) return ActionResult.PASS_TO_DEFAULT_BLOCK_ACTION;
        stack.decrementUnlessCreative(1, player);
        world.setBlockState(pos, after(state, vessel.get(), Mending.addOne(held, whole)), Block.NOTIFY_ALL);
        world.playSound(null, pos, SoundEvents.BLOCK_DECORATED_POT_INSERT, SoundCategory.BLOCKS, INSERT_VOLUME, INSERT_PITCH);
        world.emitGameEvent(player, GameEvent.BLOCK_CHANGE, pos);
        return ActionResult.SUCCESS;
    }

    /** The block a broken vessel becomes at a new count: itself with more shards, or the mended vessel once whole. */
    static BlockState after(BlockState broken, RuinVessel vessel, int count) {
        if (count < ((BrokenVesselBlock) broken.getBlock()).whole) return broken.with(SHARDS, count);
        BlockState mended = vessel.mended().getDefaultState();
        if (mended.contains(MendedPotBlock.MENDED)) mended = mended.with(MendedPotBlock.MENDED, true);
        if (mended.contains(Properties.WATERLOGGED)) mended = mended.with(Properties.WATERLOGGED, broken.get(WATERLOGGED));
        return mended;
    }

    @Override
    protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return STAGE_SHAPES[Mending.stage(state.get(SHARDS), whole) - 1];
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return state.get(WATERLOGGED) ? Fluids.WATER.getStill(false) : super.getFluidState(state);
    }

    @Override
    protected BlockState getStateForNeighborUpdate(BlockState state, WorldView world, ScheduledTickView tickView, BlockPos pos,
                                                   Direction direction, BlockPos neighborPos, BlockState neighborState, Random random) {
        if (state.get(WATERLOGGED)) tickView.scheduleFluidTick(pos, Fluids.WATER, Fluids.WATER.getTickRate(world));
        return super.getStateForNeighborUpdate(state, world, tickView, pos, direction, neighborPos, neighborState, random);
    }
}

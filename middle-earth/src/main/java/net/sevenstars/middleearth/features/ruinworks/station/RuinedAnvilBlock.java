package net.sevenstars.middleearth.features.ruinworks.station;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.IntProperty;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

import java.util.List;
import java.util.function.Supplier;

/**
 * A ruined treated anvil, one block. Patched with ingots, it is finished by smithing-hammer blows struck with
 * right-clicks, each wearing the hammer by one; the blows so far are its state. It keeps the working anvil's outline.
 */
public class RuinedAnvilBlock extends RuinBlock {
    public static final IntProperty BLOWS = IntProperty.of("blows", 0, RuinStation.MAX_BLOWS - 1);

    private final Supplier<Block> working;

    /** @param working the anvil it is a ruin of, whose outline it keeps */
    public RuinedAnvilBlock(Settings settings, Supplier<Block> working) {
        super(settings);
        this.working = working;
        setDefaultState(getStateManager().getDefaultState().with(FACING, Direction.NORTH).with(STAGE, RuinStage.CRACKED)
            .with(BLOWS, 0));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(FACING, STAGE, BLOWS);
    }

    @Override
    protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return working.get().getDefaultState().with(FACING, state.get(FACING)).getOutlineShape(world, pos, context);
    }

    @Override
    protected BlockPos anchor(BlockPos pos, BlockState state) {
        return pos;
    }

    @Override
    protected List<BlockPos> cells(BlockPos anchor, Direction facing, RuinStage stage) {
        return List.of(anchor);
    }

    @Override
    protected BlockState cellState(BlockState anchorState, BlockPos anchor, BlockPos cell, RuinStage stage) {
        return anchorState.with(STAGE, stage).with(BLOWS, 0);
    }

    @Override
    protected int blowsStruck(BlockState state) {
        return state.get(BLOWS);
    }

    @Override
    protected ActionResult strike(ItemStack hammer, BlockState state, World world, BlockPos pos, PlayerEntity player,
                                  Hand hand, RuinStation station) {
        if (world.isClient()) return ActionResult.SUCCESS;
        hammer.damage(1, player, hand);
        int struck = state.get(BLOWS) + 1;
        if (struck >= station.blows()) {
            advance((ServerWorld) world, pos, state, station, player);
        } else {
            play(world, pos, SoundEvents.BLOCK_ANVIL_USE);
            world.setBlockState(pos, state.with(BLOWS, struck), Block.NOTIFY_ALL);
        }
        return ActionResult.SUCCESS;
    }
}

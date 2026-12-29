package net.sevenstars.middleearth.features.ruinworks.station;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.util.List;

/** A ruined two-block forge: the lower block anchors it, the upper is its chimney. Both are there at every stage. */
public class RuinedForgeBlock extends RuinBlock {
    public static final BooleanProperty UPPER = BooleanProperty.of("upper");

    public RuinedForgeBlock(Settings settings) {
        super(settings);
        setDefaultState(getStateManager().getDefaultState().with(FACING, Direction.NORTH).with(STAGE, RuinStage.CRACKED)
            .with(UPPER, false));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(FACING, STAGE, UPPER);
    }

    @Override
    protected BlockPos anchor(BlockPos pos, BlockState state) {
        return state.get(UPPER) ? pos.down() : pos;
    }

    @Override
    protected List<BlockPos> cells(BlockPos anchor, Direction facing, RuinStage stage) {
        return List.of(anchor, anchor.up());
    }

    @Override
    protected BlockState cellState(BlockState anchorState, BlockPos anchor, BlockPos cell, RuinStage stage) {
        return anchorState.with(STAGE, stage).with(UPPER, !cell.equals(anchor));
    }
}

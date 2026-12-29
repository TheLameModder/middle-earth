package net.sevenstars.middleearth.block.special.pots;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;

/**
 * A pot that can be mended from ruin shards: one of the mod's lootable pots (it holds one stack and shatters like a
 * decorated pot), with a {@code mended} state that shows the mend lines and stays with the item when it is picked up.
 */
public class MendedPotBlock extends LootablePotBlock {
    /** Mended from shards: drawn with its mend lines. Shared with the other vessels shards can mend. */
    public static final BooleanProperty MENDED = BooleanProperty.of("mended");
    private final VoxelShape shape;

    public MendedPotBlock(Settings settings, VoxelShape shape) {
        super(settings);
        this.shape = shape;
        setDefaultState(getDefaultState().with(MENDED, false));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        super.appendProperties(builder);
        builder.add(MENDED);
    }

    @Override
    protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return shape;
    }
}

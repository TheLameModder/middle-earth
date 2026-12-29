package net.sevenstars.middleearth.features.smithing.ithildin;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.IntProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;
import net.sevenstars.middleearth.block.special.doors.LargeThickDoorBlock;

/**
 * A great stone door, five high, four wide and half a block deep, whose ithildin shows only by night under the open sky.
 * One part, the controller, checks its light now and then, as the inlaid stones do, and lights or darkens all twenty
 * parts together, so the door wakes at dusk and fades at dawn as one. Opening and closing keep the light it has.
 */
public class IthildinDoorBlock extends LargeThickDoorBlock {
    public static final IntProperty PART = IntProperty.of("part", 0, 19);
    public static final BooleanProperty LIT = Properties.LIT;
    /** The bottom block of the second column from the hinge. */
    public static final int CONTROLLER = 5;
    private static final int CHECK_EVERY = 100;
    private static final int CHECK_SPREAD = 20;

    public IthildinDoorBlock(Settings settings) {
        super(settings);
        this.doorHeight = 5;
        this.doorWidth = 4;
        setDefaultState(getDefaultState().with(LIT, false));
    }

    @Override
    public IntProperty getPart() {
        return PART;
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        super.appendProperties(builder);
        builder.add(LIT);
    }

    @Override
    protected void onBlockAdded(BlockState state, World world, BlockPos pos, BlockState oldState, boolean notify) {
        if (!world.isClient() && !oldState.isOf(this) && state.get(PART) == CONTROLLER) world.scheduleBlockTick(pos, this, 1);
    }

    @Override
    protected void scheduledTick(BlockState state, ServerWorld world, BlockPos pos, Random random) {
        if (state.get(PART) != CONTROLLER) return;
        lightAll(world, pos, state, IthildinInlay.InlaidBlock.shines(world, pos));
        world.scheduleBlockTick(pos, this, CHECK_EVERY + random.nextInt(CHECK_SPREAD));
    }

    // Doors set by structures never get onBlockAdded, so a random tick on any part starts the controller's checks.
    @Override
    protected void randomTick(BlockState state, ServerWorld world, BlockPos pos, Random random) {
        BlockPos controller = partPos(pos, state, CONTROLLER);
        if (!world.isChunkLoaded(controller.getX() >> 4, controller.getZ() >> 4)) return;
        BlockState at = world.getBlockState(controller);
        if (at.isOf(this) && at.get(PART) == CONTROLLER && !world.getBlockTickScheduler().isQueued(controller, this)) {
            world.scheduleBlockTick(controller, this, 1);
        }
    }

    private void lightAll(ServerWorld world, BlockPos controller, BlockState state, boolean lit) {
        for (int part = 0; part < doorWidth * doorHeight; part++) {
            BlockPos pos = partPos(controller, state, part);
            if (!world.isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4)) continue;
            BlockState at = world.getBlockState(pos);
            if (at.isOf(this) && at.get(LIT) != lit) world.setBlockState(pos, at.with(LIT, lit), Block.NOTIFY_LISTENERS);
        }
    }
}

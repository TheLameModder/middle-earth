package net.sevenstars.middleearth.block.special.lapidarytable;

import com.mojang.serialization.MapCodec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.HorizontalFacingBlock;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.screen.NamedScreenHandlerFactory;
import net.minecraft.screen.ScreenHandlerContext;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.EnumProperty;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.BlockMirror;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.sevenstars.middleearth.block.registration.BlockEntityRegistryME;
import net.sevenstars.middleearth.gui.lapidarytable.GemStudyScreenHandler;
import org.jetbrains.annotations.Nullable;

/** The Gem Study Bench, a candlelit table where raw gems are read by refraction before they can be cut. */
public class GemStudyBenchBlock extends BlockWithEntity {
    public static final MapCodec<GemStudyBenchBlock> CODEC = createCodec(GemStudyBenchBlock::new);
    public static final EnumProperty<Direction> FACING = HorizontalFacingBlock.FACING;

    private static final double[][] BOXES = {{0, 9, 0, 16, 12.25, 16}, {1, 0, 1, 3, 9, 4}, {1, 0, 12, 3, 9, 15},
        {13, 0, 1, 15, 9, 4}, {13, 0, 12, 15, 9, 15}};
    private static final VoxelShape[] SHAPES = LapidaryShapes.byFacing(BOXES);

    public GemStudyBenchBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState().with(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends BlockWithEntity> getCodec() {
        return CODEC;
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public @Nullable BlockState getPlacementState(ItemPlacementContext ctx) {
        return getDefaultState().with(FACING, ctx.getHorizontalPlayerFacing().getOpposite());
    }

    @Override
    protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPES[state.get(FACING).getHorizontalQuarterTurns()];
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (!world.isClient() && world.getBlockEntity(pos) instanceof GemStudyBenchBlockEntity bench) {
            ServerPlayerEntity other = bench.users().other(player);
            if (other != null) {
                player.sendMessage(Text.translatable("message.middle-earth.lapidary_table.in_use", other.getDisplayName()), false);
                return ActionResult.SUCCESS;
            }
            player.openHandledScreen(createScreenHandlerFactory(state, world, pos));
        }
        return ActionResult.SUCCESS;
    }

    @Override
    protected @Nullable NamedScreenHandlerFactory createScreenHandlerFactory(BlockState state, World world, BlockPos pos) {
        if (!(world.getBlockEntity(pos) instanceof GemStudyBenchBlockEntity bench)) {
            return null;
        }
        return new SimpleNamedScreenHandlerFactory((syncId, inventory, player) ->
            new GemStudyScreenHandler(syncId, inventory, ScreenHandlerContext.create(world, pos), bench),
            Text.translatable("container.middle-earth.gem_study_bench"));
    }

    @Override
    public @Nullable BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new GemStudyBenchBlockEntity(pos, state);
    }

    @Override
    public @Nullable <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state,
                                                                         BlockEntityType<T> type) {
        return world.isClient()
            ? validateTicker(type, BlockEntityRegistryME.GEM_STUDY_BENCH, GemStudyBenchBlockEntity::clientTick)
            : null;
    }

    @Override
    protected BlockState rotate(BlockState state, BlockRotation rotation) {
        return state.with(FACING, rotation.rotate(state.get(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, BlockMirror mirror) {
        return state.rotate(mirror.getRotation(state.get(FACING)));
    }
}

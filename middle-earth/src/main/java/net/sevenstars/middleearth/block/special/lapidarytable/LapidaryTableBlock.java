package net.sevenstars.middleearth.block.special.lapidarytable;

import com.mojang.serialization.MapCodec;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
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
import net.minecraft.item.ItemStack;
import net.minecraft.screen.NamedScreenHandlerFactory;
import net.minecraft.screen.ScreenHandlerContext;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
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
import net.sevenstars.middleearth.gui.lapidarytable.LapidaryScreenHandler;
import net.sevenstars.middleearth.recipe.lapidary.LapidaryTools;
import org.jetbrains.annotations.Nullable;

/**
 * The Lapidary Table, where studied gems are faceted on the wheel. Sneaking with a lapidary upgrade in hand fits it;
 * sneaking empty-handed takes the last one back. One player cuts at a time.
 */
public class LapidaryTableBlock extends BlockWithEntity {
    public static final MapCodec<LapidaryTableBlock> CODEC = createCodec(LapidaryTableBlock::new);
    public static final EnumProperty<Direction> FACING = HorizontalFacingBlock.FACING;
    public static final BooleanProperty CUTTING = BooleanProperty.of("cutting");

    private static final double[][] BOXES = {{0, 9, 0, 16, 12, 16}, {1, 0, 1, 3, 9, 4}, {1, 0, 12, 3, 9, 15},
        {13, 0, 1, 15, 9, 4}, {13, 0, 12, 15, 9, 15}};
    private static final VoxelShape[] SHAPES = LapidaryShapes.byFacing(BOXES);

    public LapidaryTableBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState().with(FACING, Direction.NORTH).with(CUTTING, false));
    }

    @Override
    protected MapCodec<? extends BlockWithEntity> getCodec() {
        return CODEC;
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(FACING, CUTTING);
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
        if (!world.isClient() && world.getBlockEntity(pos) instanceof LapidaryTableBlockEntity table) {
            if (player.isSneaking()) {
                table.removeUpgrade(player);
                return ActionResult.SUCCESS;
            }
            ServerPlayerEntity other = table.users().other(player);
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
        if (!(world.getBlockEntity(pos) instanceof LapidaryTableBlockEntity table)) {
            return null;
        }
        return new SimpleNamedScreenHandlerFactory((syncId, inventory, player) ->
            new LapidaryScreenHandler(syncId, inventory, ScreenHandlerContext.create(world, pos), table),
            Text.translatable("container.middle-earth.lapidary_table"));
    }

    @Override
    public @Nullable BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new LapidaryTableBlockEntity(pos, state);
    }

    @Override
    public @Nullable <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state,
                                                                         BlockEntityType<T> type) {
        return world.isClient() ? null
            : validateTicker(type, BlockEntityRegistryME.LAPIDARY_TABLE, LapidaryTableBlockEntity::serverTick);
    }

    @Override
    protected BlockState rotate(BlockState state, BlockRotation rotation) {
        return state.with(FACING, rotation.rotate(state.get(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, BlockMirror mirror) {
        return state.rotate(mirror.getRotation(state.get(FACING)));
    }

    /** Sneak-using an upgrade on the table fits it, before the block's own sneak action takes the last one back. */
    public static void registerEvents() {
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            ItemStack stack = player.getStackInHand(hand);
            if (player.isSpectator() || !player.isSneaking() || LapidaryTools.slotOf(stack.getItem()) == null
                || !(world.getBlockState(hit.getBlockPos()).getBlock() instanceof LapidaryTableBlock)) {
                return ActionResult.PASS;
            }
            if (!world.isClient() && world.getBlockEntity(hit.getBlockPos()) instanceof LapidaryTableBlockEntity table) {
                table.install(player, stack);
            }
            return ActionResult.SUCCESS;
        });
    }
}

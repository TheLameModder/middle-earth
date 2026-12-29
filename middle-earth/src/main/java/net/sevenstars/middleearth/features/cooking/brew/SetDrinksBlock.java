package net.sevenstars.middleearth.features.cooking.brew;

import com.mojang.serialization.MapCodec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;
import net.minecraft.world.tick.ScheduledTickView;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.item.DataComponentTypesME;
import org.jetbrains.annotations.Nullable;

/**
 * Drinks set down on a block top: up to four vessels, one per quarter, or one large vessel (a decanter or wide bottle,
 * by item tag) alone in the middle. Crouch + use a vessel on a block top or on this to set it down; use a full one to
 * drink it where it stands (the empty vessel stays), use an empty one to pick it up, crouch + use with an empty hand to
 * pick up any one. The block goes when the last vessel does.
 */
public class SetDrinksBlock extends BlockWithEntity {
    private final net.sevenstars.middleearth.perf.ShapeMemo middleearth$outlineShapeMemo = new net.sevenstars.middleearth.perf.ShapeMemo();
    private final net.sevenstars.middleearth.perf.ShapeMemo middleearth$collisionShapeMemo = new net.sevenstars.middleearth.perf.ShapeMemo();

    /** Vessels too wide for a quarter at full size; each takes the whole block. */
    public static final TagKey<Item> LARGE_VESSELS = TagKey.of(RegistryKeys.ITEM, MiddleEarth.id("large_drink_vessels"));
    /** Tankards, cups and the wine glass: drawn at the scale they're held, so their pixels match from hand to table. */
    public static final TagKey<Item> SMALL_VESSELS = TagKey.of(RegistryKeys.ITEM, MiddleEarth.id("small_drink_vessels"));
    public static final BooleanProperty[] SLOTS = {BooleanProperty.of("slot_0"), BooleanProperty.of("slot_1"),
        BooleanProperty.of("slot_2"), BooleanProperty.of("slot_3")};
    /** A large vessel stands alone, in slot 0, drawn in the middle. */
    public static final BooleanProperty LARGE = BooleanProperty.of("large");
    // quarter outlines are as tall as the tallest quarter vessel (the wine bottle, 15 px); the large one as the decanter
    private static final VoxelShape[] SLOT_SHAPES = {Block.createCuboidShape(1, 0, 1, 8, 15, 8), Block.createCuboidShape(8, 0, 1, 15, 15, 8),
        Block.createCuboidShape(1, 0, 8, 8, 15, 15), Block.createCuboidShape(8, 0, 8, 15, 15, 15)};
    private static final VoxelShape LARGE_SHAPE = Block.createCuboidShape(3, 0, 3, 13, 16, 13);
    /** Sparkling-wine bubbles rise from about a bottle's shoulder, or the rim of a cup or glass (drawn smaller). */
    private static final double BUBBLE_Y = 0.6, BUBBLE_Y_SMALL = 0.35;

    public SetDrinksBlock(Settings settings) {
        super(settings);
        BlockState state = getDefaultState();
        for (BooleanProperty slot : SLOTS) state = state.with(slot, false);
        setDefaultState(state.with(LARGE, false));
    }

    @Override
    protected MapCodec<? extends BlockWithEntity> getCodec() {
        return createCodec(SetDrinksBlock::new);
    }

    /** The quarter of a block a hit falls in: 0 north-west, 1 north-east, 2 south-west, 3 south-east. */
    public static int slotAt(BlockPos pos, Vec3d hit) {
        double x = hit.x - pos.getX(), z = hit.z - pos.getZ();
        return (x >= 0.5 ? 1 : 0) + (z >= 0.5 ? 2 : 0);
    }

    /** The slot a hit on this block means: the large vessel's wherever it lands, otherwise the quarter. */
    private static int slotOf(BlockState state, BlockPos pos, Vec3d hit) {
        return state.get(LARGE) ? 0 : slotAt(pos, hit);
    }

    public static boolean isLarge(ItemStack vessel) {
        return vessel.isIn(LARGE_VESSELS);
    }

    public static boolean isSmall(ItemStack vessel) {
        return vessel.isIn(SMALL_VESSELS);
    }

    /** Sets a vessel down for a crouching player using it on a block; PASS when it can't go there. */
    public static ActionResult setDown(ItemUsageContext context) {
        World world = context.getWorld();
        BlockPos pos = context.getBlockPos();
        BlockState clicked = world.getBlockState(pos);
        ItemStack held = context.getStack();
        boolean large = isLarge(held);
        int slot = large ? 0 : slotAt(pos, context.getHitPos());
        if (!clicked.isOf(BrewBlocks.SET_DRINKS)) {
            if (context.getSide() != Direction.UP) return ActionResult.PASS;
            pos = pos.up();
            if (!world.getBlockState(pos).isReplaceable() || !world.getFluidState(pos).isEmpty()) return ActionResult.PASS;
            BlockState placed = BrewBlocks.SET_DRINKS.getDefaultState();
            if (!placed.canPlaceAt(world, pos)) return ActionResult.PASS;
            if (world.isClient()) return ActionResult.SUCCESS;
            world.setBlockState(pos, placed, Block.NOTIFY_ALL);
        } else if (large || clicked.get(LARGE) || clicked.get(SLOTS[slot])) {
            // a large vessel needs the block to itself, and a block holding one has no room left
            return ActionResult.FAIL;
        } else if (world.isClient()) {
            return ActionResult.SUCCESS;
        }
        if (world.getBlockEntity(pos) instanceof SetDrinksBlockEntity drinks) {
            drinks.put(slot, held.copyWithCount(1));
            if (context.getPlayer() == null || !context.getPlayer().isCreative()) held.decrement(1);
            world.playSound(null, pos, SoundEvents.BLOCK_DECORATED_POT_INSERT, SoundCategory.BLOCKS, 0.6F, 1.2F);
        }
        return ActionResult.SUCCESS;
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        int slot = slotOf(state, pos, hit.getPos());
        if (!state.get(slot(slot)) || !(world.getBlockEntity(pos) instanceof SetDrinksBlockEntity drinks)) return ActionResult.PASS;
        ItemStack vessel = drinks.get(slot);
        if (world.isClient()) return ActionResult.SUCCESS;
        if (DrinkVesselItem.isFull(vessel) && !player.isSneaking()) {
            vessel.getItem().finishUsing(vessel.copy(), world, player);
            world.playSound(null, pos, SoundEvents.ENTITY_GENERIC_DRINK.value(), SoundCategory.PLAYERS, 0.8F, 1.0F);
            drinks.put(slot, new ItemStack(vessel.getItem()));
        } else {
            player.giveOrDropStack(vessel.copy());
            drinks.put(slot, ItemStack.EMPTY);
        }
        return ActionResult.SUCCESS;
    }

    private static BooleanProperty slot(int slot) {
        return SLOTS[slot];
    }

    @Override
    protected boolean canPlaceAt(BlockState state, WorldView world, BlockPos pos) {
        return Block.sideCoversSmallSquare(world, pos.down(), Direction.UP);
    }

    @Override
    protected BlockState getStateForNeighborUpdate(BlockState state, WorldView world, ScheduledTickView tickView, BlockPos pos, Direction direction,
                                                   BlockPos neighborPos, BlockState neighborState, Random random) {
        return !state.canPlaceAt(world, pos) ? Blocks.AIR.getDefaultState()
            : super.getStateForNeighborUpdate(state, world, tickView, pos, direction, neighborPos, neighborState, random);
    }

    @Override
    protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        VoxelShape shape = middleearth$outlineShapeMemo.get(state);
        return shape != null ? shape : middleearth$outlineShapeMemo.put(state, middleearth$computeOutlineShape(state));
    }

    private VoxelShape middleearth$computeOutlineShape(BlockState state) {
        if (state.get(LARGE)) return LARGE_SHAPE;
        VoxelShape shape = VoxelShapes.empty();
        for (int i = 0; i < 4; i++) if (state.get(SLOTS[i])) shape = VoxelShapes.union(shape, SLOT_SHAPES[i]);
        return shape.isEmpty() ? SLOT_SHAPES[0] : shape;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        VoxelShape shape = middleearth$collisionShapeMemo.get(state);
        return shape != null ? shape : middleearth$collisionShapeMemo.put(state, middleearth$computeCollisionShape(state));
    }

    private VoxelShape middleearth$computeCollisionShape(BlockState state) {
        return VoxelShapes.empty();
    }

    // a sparkling wine set down sends up a few small bubbles from its vessel
    @Override
    public void randomDisplayTick(BlockState state, World world, BlockPos pos, Random random) {
        if (!(world.getBlockEntity(pos) instanceof SetDrinksBlockEntity drinks)) return;
        boolean large = state.get(LARGE);
        for (int i = 0; i < 4; i++) {
            ItemStack vessel = drinks.get(i);
            BrewContents drink = vessel.get(DataComponentTypesME.BREW);
            if (drink == null || !Dorwinion.sparkling(drink) || random.nextInt(3) != 0) continue;
            double x = pos.getX() + (large ? 0.5 : SetDrinksLayout.centreX(i)) + (random.nextDouble() - 0.5) * 0.1;
            double z = pos.getZ() + (large ? 0.5 : SetDrinksLayout.centreZ(i)) + (random.nextDouble() - 0.5) * 0.1;
            world.addParticleClient(ParticleTypes.BUBBLE_POP, x, pos.getY() + (isSmall(vessel) ? BUBBLE_Y_SMALL : BUBBLE_Y) + random.nextDouble() * 0.1, z, 0, 0.02, 0);
        }
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(SLOTS);
        builder.add(LARGE);
    }

    @Nullable
    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new SetDrinksBlockEntity(pos, state);
    }
}

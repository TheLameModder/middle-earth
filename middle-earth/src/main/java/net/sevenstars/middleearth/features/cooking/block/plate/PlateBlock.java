package net.sevenstars.middleearth.features.cooking.block.plate;

import net.sevenstars.middleearth.features.cooking.CookingBlockEntities;

import com.mojang.serialization.MapCodec;
import net.minecraft.block.*;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.*;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.EnumProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.*;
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
import net.minecraft.world.tick.TickPriority;
import net.sevenstars.middleearth.common.food.TableEvents;
import net.sevenstars.middleearth.features.meals.Meals;
import org.jetbrains.annotations.Nullable;

public class PlateBlock extends BlockWithEntity {
    private final net.sevenstars.middleearth.perf.ShapeMemo middleearth$outlineShapeMemo = new net.sevenstars.middleearth.perf.ShapeMemo();

    public static final EnumProperty<Direction> FACING = Properties.HORIZONTAL_FACING;
    public static final BooleanProperty UTENSILS = BooleanProperty.of("utensils");

    public PlateBlock(Settings settings) {
        super(settings);

        setDefaultState(getDefaultState().with(FACING, Direction.NORTH).with(UTENSILS, false));
    }

    @Override
    protected MapCodec<? extends BlockWithEntity> getCodec() {
        return PlateBlock.createCodec(PlateBlock::new);
    }

    @Override
    public void onPlaced(World world, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack itemStack) {
        super.onPlaced(world, pos, state, placer, itemStack);
        PlateBlockEntity plateBlockEntity = (PlateBlockEntity) world.getBlockEntity(pos);
        if(plateBlockEntity != null && world instanceof ServerWorld serverWorld) {
            ContainerLootComponent containerLootComponent = itemStack.get(DataComponentTypes.CONTAINER_LOOT);
            if(containerLootComponent != null) {
                plateBlockEntity.setLootTable(containerLootComponent.lootTable(), containerLootComponent.seed());
            }
        }
    }

    @Override
    protected void onBlockAdded(BlockState state, World world, BlockPos pos, BlockState oldState, boolean notify) {
        super.onBlockAdded(state, world, pos, oldState, notify);
        PlateBlockEntity plateBlockEntity = (PlateBlockEntity) world.getBlockEntity(pos);
        if(plateBlockEntity != null && world instanceof ServerWorld serverWorld) {
            serverWorld.scheduleBlockTick(pos, this, 1, TickPriority.NORMAL);
        }
    }

    @Override
    protected void scheduledTick(BlockState state, ServerWorld world, BlockPos pos, Random random) {
        super.scheduledTick(state, world, pos, random);
        PlateBlockEntity plateBlockEntity = (PlateBlockEntity) world.getBlockEntity(pos);
        if(plateBlockEntity == null) return;
        if(plateBlockEntity.isBlockPlaced()) {
            plateBlockEntity.generateItem(world);
        }
        if(plateBlockEntity.hasPendingLoot()) plateBlockEntity.setBlockPlaced();
    }

    @Override
    protected void randomTick(BlockState state, ServerWorld world, BlockPos pos, Random random) {
        PlateBlockEntity plateBlockEntity = (PlateBlockEntity) world.getBlockEntity(pos);
        if(plateBlockEntity != null && plateBlockEntity.isBlockPlaced()) {
            plateBlockEntity.generateItem(world);
        }
        super.randomTick(state, world, pos, random);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state, BlockEntityType<T> type) {
        if (!world.isClient()) {
            return PlateBlock.validateTicker(world, type, CookingBlockEntities.PLATE);
        }
        return super.getTicker(world, state, type);
    }

    private static <T extends BlockEntity> BlockEntityTicker<T> validateTicker(World world, BlockEntityType<T> type, BlockEntityType<PlateBlockEntity> plate) {
        return PlateBlock.validateTicker(type, plate, PlateBlockEntity::tick);
    }

    @Override
    protected boolean canPlaceAt(BlockState state, WorldView world, BlockPos pos) {
        return Block.sideCoversSmallSquare(world, pos.down(), Direction.UP);
    }

    @Override
    protected BlockState getStateForNeighborUpdate(BlockState state, WorldView world, ScheduledTickView tickView, BlockPos pos, Direction direction, BlockPos neighborPos, BlockState neighborState, Random random) {
        return !state.canPlaceAt(world, pos) ?
                Blocks.AIR.getDefaultState() : super.getStateForNeighborUpdate(state, world, tickView, pos, direction, neighborPos, neighborState, random);
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        ActionResult result = onEat(world, pos, player);
        if(result == ActionResult.PASS || result == ActionResult.FAIL) {
            if(world instanceof ServerWorld serverWorld) {
                boolean hasUtensils = state.get(UTENSILS);
                serverWorld.setBlockState(pos, state.with(UTENSILS, !hasUtensils), 2);
            }
        }

        return result;
    }

    protected static ActionResult onEat(World world, BlockPos pos, PlayerEntity player) {
        if (world.isClient()) {
            if (tryEat(world, pos, player).isAccepted()) {
                return ActionResult.SUCCESS;
            }
            if (player.getStackInHand(Hand.MAIN_HAND).isEmpty()) {
                return ActionResult.CONSUME;
            }
        }
        return tryEat(world, pos, player);
    }

    protected static ActionResult tryEat(World world, BlockPos pos, PlayerEntity player) {
        PlateBlockEntity plateBlockEntity = (PlateBlockEntity) world.getBlockEntity(pos);
        if(plateBlockEntity == null) return ActionResult.FAIL;

        ItemStack food = plateBlockEntity.getStack();
        if(food == null || food.isEmpty()) {
            return ActionResult.PASS;
        }
        FoodComponent foodComponent = food.get(DataComponentTypes.FOOD);
        ConsumableComponent consumableComponent = food.get(DataComponentTypes.CONSUMABLE);
        boolean edible = foodComponent != null && consumableComponent != null;
        boolean held = world instanceof ServerWorld server && TableEvents.HOLDS.invoker().holds(server, pos);
        if (!player.canConsume(false)) {
            // table fare that isn't food (honeycomb, butter) can be taken back on a full belly, unless a meal keeps it
            if (!edible && !held) takeBack(world, player, plateBlockEntity, food);
            return edible || held ? ActionResult.PASS : ActionResult.SUCCESS;
        }
        // a laid meal feeds a share itself; the dishes stay until the last serving clears the table
        if (world instanceof ServerWorld serverWorld && player instanceof ServerPlayerEntity eater && TableEvents.SERVE.invoker().serve(serverWorld, pos, eater)) {
            plateBlockEntity.update();
            return ActionResult.SUCCESS;
        }
        if (!edible) {
            if (!held) takeBack(world, player, plateBlockEntity, food);
            return ActionResult.SUCCESS;
        }
        if(foodComponent != null && consumableComponent != null) {
            // feeds the dish's own food and saturation, as eating it from the hand would
            foodComponent.onConsume(player.getEntityWorld(), player, food, consumableComponent);
            // the food's own effects too (a seasoned dish's cure)
            if (!world.isClient()) consumableComponent.onConsumeEffects().forEach(effect -> effect.onConsume(world, food, player));
            world.emitGameEvent(player, GameEvent.EAT, pos);

            ItemStack remainderItem = ItemStack.EMPTY;
            UseRemainderComponent useRemainderComponent = food.get(DataComponentTypes.USE_REMAINDER);
            if(useRemainderComponent != null) remainderItem = useRemainderComponent.convertInto();
            plateBlockEntity.setStack(remainderItem);
        }

        return ActionResult.SUCCESS;
    }

    private static void takeBack(World world, PlayerEntity player, PlateBlockEntity plate, ItemStack fare) {
        if (world.isClient()) return;
        // no meal holds it, so any count it carried from one is spent
        ItemStack back = fare.copy();
        back.remove(Meals.MEAL_SHARE);
        player.getInventory().offerOrDrop(back);
        plate.setStack(ItemStack.EMPTY);
    }

    @Override
    protected ActionResult onUseWithItem(ItemStack stack, BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
        if(stack.getItem() instanceof BlockItem blockItem) {
            if(blockItem.getBlock() instanceof PlateBlock) {
                return ActionResult.PASS;
            }
        }

        if(stack.contains(DataComponentTypes.FOOD) || stack.isIn(TableEvents.TABLE_FARE)) {
            BlockEntity blockEntity = player.getEntityWorld().getBlockEntity(pos);
            if(blockEntity instanceof PlateBlockEntity plateBlockEntity) {
                ItemStack plateStack = plateBlockEntity.getStack();
                if(plateStack == null || plateStack.isEmpty()) {
                    ItemStack insertedStack = stack.copy();
                    insertedStack.setCount(1);
                    plateBlockEntity.setStack(insertedStack);
                    stack.decrementUnlessCreative(1, player);
                    return ActionResult.SUCCESS;
                } else if (world.isClient()) {
                    return onEat(world, pos, player);
                }
            } else {
                return ActionResult.FAIL;
            }
        }

        return super.onUseWithItem(stack, state, world, pos, player, hand, hit);
    }

    @Override
    protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        VoxelShape shape = middleearth$outlineShapeMemo.get(state);
        return shape != null ? shape : middleearth$outlineShapeMemo.put(state, middleearth$computeOutlineShape(state));
    }

    private VoxelShape middleearth$computeOutlineShape(BlockState state) {
        return Block.createCuboidShape(3.0, 0.0, 3.0, 13.0, 1.0, 13.0);
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(FACING, UTENSILS);
        super.appendProperties(builder);
    }

    @Nullable
    public BlockState getPlacementState(ItemPlacementContext ctx) {
        Direction[] var3 = ctx.getPlacementDirections();
        int var4 = var3.length;

        for(int var5 = 0; var5 < var4; ++var5) {
            Direction direction = var3[var5];
            if (direction.getAxis() == Direction.Axis.Y) {
                BlockState blockState = this.getDefaultState().with(Properties.HORIZONTAL_FACING, ctx.getHorizontalPlayerFacing().getOpposite()).with(UTENSILS, false);
                if (blockState.canPlaceAt(ctx.getWorld(), ctx.getBlockPos())) {
                    return blockState;
                }
            }
        }
        return null;
    }

    @Nullable
    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new PlateBlockEntity(pos, state);
    }

    @Override
    public BlockState rotate(BlockState state, BlockRotation rotation) {
        return state.with(FACING, rotation.rotate(state.get(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, BlockMirror mirror) {
        return state.rotate(mirror.getRotation(state.get(FACING)));
    }
}

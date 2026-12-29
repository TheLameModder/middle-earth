package net.sevenstars.middleearth.features.ruinworks.station;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventories;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.state.property.EnumProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.BlockMirror;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import net.minecraft.world.event.GameEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A ruined forge, anvil or foundry found in an old site, mended where it stands: as found it is cracked, one repair
 * patches it, the last swaps in the working station, unlit, facing the same way. What each repair takes is data
 * ({@link RuinStation}). Using any of a stage's inputs on any cell takes the whole stage's inputs from the player's
 * inventory at once, or says what is still missing; an empty hand says what the next repair needs. Breaking any
 * cell takes the whole ruin, and only its anchor cell drops the salvage, so it drops once.
 * <p>
 * Subclasses lay out the cells: which cell anchors the ruin, which cells it has at a stage, and room checks.
 */
public abstract class RuinBlock extends Block {
    public static final EnumProperty<Direction> FACING = Properties.HORIZONTAL_FACING;
    public static final EnumProperty<RuinStage> STAGE = EnumProperty.of("stage", RuinStage.class);

    public static final String NEEDS_KEY = "message.middle-earth.ruin_station.needs";
    public static final String MISSING_KEY = "message.middle-earth.ruin_station.missing";
    public static final String BLOWS_KEY = "message.middle-earth.ruin_station.blows";
    public static final String CRACKED_KEY = "message.middle-earth.ruin_station.cracked";
    public static final String PATCHED_KEY = "message.middle-earth.ruin_station.patched";

    private static final float REPAIR_VOLUME = 1.0F, REPAIR_PITCH = 0.8F;
    // cells cleared before the swap: no drops, no neighbour shape updates, no replace callbacks
    private static final int QUIET_CLEAR = Block.NOTIFY_LISTENERS | Block.SKIP_DROPS | Block.FORCE_STATE;

    protected RuinBlock(Settings settings) {
        super(settings);
    }

    /** The cell holding the ruin's salvage: the forge's lower block, the foundry's hearth, the anvil itself. */
    protected abstract BlockPos anchor(BlockPos pos, BlockState state);

    /** Every cell the ruin has at a stage, as positions from its anchor. */
    protected abstract List<BlockPos> cells(BlockPos anchor, Direction facing, RuinStage stage);

    /** The ruin's state in one of its cells, at a stage. */
    protected abstract BlockState cellState(BlockState anchorState, BlockPos anchor, BlockPos cell, RuinStage stage);

    /** Whether the cells the next stage adds are free; a ruin that doesn't grow always has room. */
    protected boolean roomFor(World world, BlockPos anchor, BlockState anchorState) {
        return true;
    }

    /** The message when the next stage has no room. */
    protected Text noRoom() {
        return Text.empty();
    }

    /** A strike with a smithing hammer on a patched ruin; only an anvil takes them. */
    protected ActionResult strike(ItemStack hammer, BlockState state, World world, BlockPos pos, PlayerEntity player,
                                  Hand hand, RuinStation station) {
        return ActionResult.PASS;
    }

    @Override
    protected ActionResult onUseWithItem(ItemStack stack, BlockState state, World world, BlockPos pos, PlayerEntity player,
                                         Hand hand, BlockHitResult hit) {
        // an empty hand goes on to onUse, which tells what the next repair needs; any other item is used as itself
        if (stack.isEmpty()) return ActionResult.PASS_TO_DEFAULT_BLOCK_ACTION;
        Optional<RuinStation> found = RuinStation.of(world.getRegistryManager(), this);
        if (found.isEmpty()) return ActionResult.PASS;
        RuinStation station = found.get();
        RuinStage stage = state.get(STAGE);
        if (stage == RuinStage.PATCHED && station.blows() > 0) {
            return stack.isIn(RuinStations.HAMMERS) ? strike(stack, state, world, pos, player, hand, station) : ActionResult.PASS;
        }
        List<RuinStation.Input> inputs = station.inputs(stage);
        if (inputs.stream().noneMatch(input -> stack.isOf(input.item()))) return ActionResult.PASS;
        if (world.isClient()) return ActionResult.SUCCESS;
        repair((ServerWorld) world, anchor(pos, state), player, station, RuinStation.counts(inputs));
        return ActionResult.SUCCESS;
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (world.isClient()) return ActionResult.SUCCESS;
        RuinStation.of(world.getRegistryManager(), this).ifPresent(station -> player.sendMessage(status(state, station), true));
        return ActionResult.SUCCESS;
    }

    private void repair(ServerWorld world, BlockPos anchor, PlayerEntity player, RuinStation station, Map<Item, Integer> needed) {
        BlockState anchorState = world.getBlockState(anchor);
        if (!anchorState.isOf(this)) return;
        PlayerInventory inventory = player.getInventory();
        if (!player.isCreative()) {
            Map<Item, Integer> held = new HashMap<>();
            needed.keySet().forEach(item -> held.put(item, inventory.count(item)));
            Map<Item, Integer> missing = RepairCount.shortfall(held, needed);
            if (!missing.isEmpty()) {
                player.sendMessage(Text.translatable(MISSING_KEY, list(missing)), true);
                return;
            }
        }
        if (!roomFor(world, anchor, anchorState)) {
            player.sendMessage(noRoom(), true);
            return;
        }
        if (!player.isCreative()) needed.forEach((item, count) -> Inventories.remove(inventory, stack -> stack.isOf(item), count, false));
        advance(world, anchor, anchorState, station, player);
    }

    /** Moves a ruin on one stage: cracked to patched, or patched to the working station. */
    protected void advance(ServerWorld world, BlockPos anchor, BlockState anchorState, RuinStation station, PlayerEntity player) {
        play(world, anchor, anchorState.getSoundGroup().getPlaceSound());
        if (anchorState.get(STAGE) == RuinStage.PATCHED) {
            finish(world, anchor, anchorState, station.result(), player);
            return;
        }
        Direction facing = anchorState.get(FACING);
        for (BlockPos cell : cells(anchor, facing, RuinStage.PATCHED)) {
            world.setBlockState(cell, cellState(anchorState, anchor, cell, RuinStage.PATCHED), Block.NOTIFY_ALL);
        }
        world.emitGameEvent(player, GameEvent.BLOCK_CHANGE, anchor);
    }

    /**
     * Swaps in the working station: the other cells are cleared without drops or updates, so nothing reacts to a
     * half-gone ruin, then the station is set at the anchor and placed as its own item would place it. Last, the
     * neighbours of every cleared cell are told once, so a torch or water beside the ruin sees the finished station.
     */
    private void finish(ServerWorld world, BlockPos anchor, BlockState anchorState, Block result, PlayerEntity player) {
        Direction facing = anchorState.get(FACING);
        List<BlockPos> cleared = cells(anchor, facing, anchorState.get(STAGE));
        for (BlockPos cell : cleared) {
            if (!cell.equals(anchor)) world.setBlockState(cell, Blocks.AIR.getDefaultState(), QUIET_CLEAR);
        }
        BlockState working = result.getDefaultState();
        if (working.contains(FACING)) working = working.with(FACING, facing);
        world.setBlockState(anchor, working, Block.NOTIFY_ALL);
        result.onPlaced(world, anchor, working, player, new ItemStack(result));
        for (BlockPos cell : cleared) {
            if (!cell.equals(anchor)) world.updateNeighbors(cell, world.getBlockState(cell).getBlock());
        }
        world.emitGameEvent(player, GameEvent.BLOCK_PLACE, anchor);
    }

    protected static void play(World world, BlockPos pos, SoundEvent sound) {
        world.playSound(null, pos, sound, SoundCategory.BLOCKS, REPAIR_VOLUME, REPAIR_PITCH);
    }

    /** What the next repair needs, for an empty-handed look. */
    protected Text status(BlockState state, RuinStation station) {
        RuinStage stage = state.get(STAGE);
        Text needs = stage == RuinStage.PATCHED && station.blows() > 0
            ? Text.translatable(BLOWS_KEY, station.blows() - blowsStruck(state))
            : list(RuinStation.counts(station.inputs(stage)));
        return Text.translatable(stage == RuinStage.CRACKED ? CRACKED_KEY : PATCHED_KEY, needs);
    }

    /** Hammer blows already struck on a patched ruin. */
    protected int blowsStruck(BlockState state) {
        return 0;
    }

    private static Text list(Map<Item, Integer> counts) {
        MutableText out = Text.empty();
        counts.forEach((item, count) -> {
            if (!out.getSiblings().isEmpty()) out.append(", ");
            out.append(Text.translatable(NEEDS_KEY, count, item.getName()));
        });
        return out;
    }

    @Override
    public BlockState onBreak(World world, BlockPos pos, BlockState state, PlayerEntity player) {
        // a cell other than the anchor breaks the anchor, so the salvage drops once from its loot, and only to a
        // player who could mine it
        BlockPos anchor = anchor(pos, state);
        BlockState anchorState = world.getBlockState(anchor);
        if (!world.isClient() && !anchor.equals(pos) && anchorState.isOf(this)) {
            world.breakBlock(anchor, !player.isCreative() && player.canHarvest(anchorState), player);
        }
        return super.onBreak(world, pos, state, player);
    }

    @Override
    protected void onStateReplaced(BlockState state, ServerWorld world, BlockPos pos, boolean moved) {
        Direction facing = state.get(FACING);
        for (BlockPos cell : cells(anchor(pos, state), facing, state.get(STAGE))) {
            BlockState there = world.getBlockState(cell);
            if (!cell.equals(pos) && there.isOf(this) && there.get(FACING) == facing) {
                world.setBlockState(cell, Blocks.AIR.getDefaultState(), Block.NOTIFY_ALL | Block.SKIP_DROPS);
            }
        }
        super.onStateReplaced(state, world, pos, moved);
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

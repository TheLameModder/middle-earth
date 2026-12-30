package net.sevenstars.middleearth.features.npcs.routine;

import net.minecraft.block.BeehiveBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.LootableContainerBlockEntity;
import net.minecraft.block.enums.ChestType;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.sevenstars.middleearth.features.npcs.classes.data.StationKind;
import net.sevenstars.middleearth.features.storage.goods.GoodsBoxes;
import net.sevenstars.middleearth.features.world.placed.PlacedBlocks;
import net.sevenstars.middleearth.features.world.placed.PlacedBy;
import org.jetbrains.annotations.Nullable;

import java.util.Set;
import java.util.function.Predicate;

public final class RoutineStores {
    private RoutineStores() {}

    /** The store at pos for one use, or null when there is none or a player's own block stands there. */
    public static @Nullable StoreView storeAt(ServerWorld world, BlockPos pos, StoreGoods goods) {
        return storeAt(world, pos, goods, Set.of());
    }

    /** The same, where incoming is every item about to be put away, so an empty box waits for its template's item. */
    public static @Nullable StoreView storeAt(ServerWorld world, BlockPos pos, StoreGoods goods, Set<Item> incoming) {
        if(isPlayersOwn(world, pos))
            return null;
        if(GoodsBoxes.isGoodsBox(world, pos))
            return new StoreView.Box(world, pos, goods, incoming);
        Inventory inventory = inventoryAt(world, pos);
        return inventory == null ? null : new StoreView.Slots(inventory);
    }

    /**
     * Whether a player placed the block at pos, or the other half of a double chest there: a player's own chest or
     * crate is never a settlement's store. The one place that decides it.
     */
    public static boolean isPlayersOwn(ServerWorld world, BlockPos pos) {
        if(PlacedBlocks.is(world, pos, PlacedBy.PLAYER))
            return true;
        BlockState state = world.getBlockState(pos);
        return state.getBlock() instanceof ChestBlock && state.get(ChestBlock.CHEST_TYPE) != ChestType.SINGLE
                && PlacedBlocks.is(world, pos.offset(ChestBlock.getFacing(state)), PlacedBy.PLAYER);
    }

    public static @Nullable Inventory inventoryAt(ServerWorld world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if(state.getBlock() instanceof ChestBlock chest)
            return ChestBlock.getInventory(chest, state, world, pos, true);
        BlockEntity entity = world.getBlockEntity(pos);
        return entity instanceof Inventory inventory ? inventory : null;
    }

    // Roll an unopened loot chest (both halves of a double) so a deposit lands on top of its loot
    public static void rollLoot(ServerWorld world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if(world.getBlockEntity(pos) instanceof LootableContainerBlockEntity lootable)
            lootable.generateLoot(null);
        if(state.getBlock() instanceof ChestBlock && state.get(ChestBlock.CHEST_TYPE) != ChestType.SINGLE
                && world.getBlockEntity(pos.offset(ChestBlock.getFacing(state))) instanceof LootableContainerBlockEntity other)
            other.generateLoot(null);
    }

    public static boolean isHive(ServerWorld world, BlockPos pos) {
        return world.getBlockState(pos).contains(BeehiveBlock.HONEY_LEVEL);
    }

    public static boolean isOven(ServerWorld world, @Nullable BlockPos station) {
        return station != null && kindOf(world.getBlockState(station)) == StationKind.OVEN;
    }

    private static @Nullable StationKind kindOf(BlockState state) {
        return StationKind.of(Registries.BLOCK.getId(state.getBlock()).getPath());
    }

    public static @Nullable Item takeFrom(ServerWorld world, BlockPos place, Predicate<ItemStack> wanted) {
        StoreView store = storeAt(world, place, StoreGoods.none(place));
        return store == null ? null : store.takeFirst(wanted);
    }

    /** Whether some of the stack would go in, by the slot rules a hopper's insert follows: a free slot that takes it, or a matching stack with space. */
    public static boolean hasRoomFor(Inventory inventory, ItemStack stack) {
        for(int slot = 0; slot < inventory.size(); slot++) {
            ItemStack held = inventory.getStack(slot);
            if(held.isEmpty() ? inventory.isValid(slot, stack)
                    : ItemStack.areItemsAndComponentsEqual(held, stack) && held.getCount() < Math.min(held.getMaxCount(), inventory.getMaxCount(held)))
                return true;
        }
        return false;
    }

    // All or nothing, since someone else may have got there first
    public static boolean take(ServerWorld world, BlockPos place, Item item, int count) {
        StoreView store = storeAt(world, place, StoreGoods.none(place));
        return store != null && store.take(item, count);
    }

    // Sound of working the block itself, like a hammer on iron at a forge or rustling hay in a stable
    public static SoundEvent workSound(BlockState station) {
        StationKind kind = kindOf(station);
        if(kind == null)
            return station.getSoundGroup().getHitSound();
        return switch (kind) {
            case FORGE -> SoundEvents.BLOCK_ANVIL_USE;
            case OVEN -> SoundEvents.BLOCK_SMOKER_SMOKE;
            case HEARTH, GRILLE, SPIT -> SoundEvents.BLOCK_CAMPFIRE_CRACKLE;
            case CROCKPOT -> SoundEvents.BLOCK_BUBBLE_COLUMN_BUBBLE_POP;
            case KEG -> SoundEvents.ITEM_BOTTLE_FILL;
            case LOOM -> SoundEvents.UI_LOOM_TAKE_RESULT;
            case WOOD_PILE -> SoundEvents.ITEM_AXE_STRIP;
            case HIVE -> SoundEvents.BLOCK_BEEHIVE_WORK;
            case LECTERN -> SoundEvents.ITEM_BOOK_PAGE_TURN;
            case GRINDSTONE -> SoundEvents.BLOCK_GRINDSTONE_USE;
            case STONECUTTER -> SoundEvents.UI_STONECUTTER_TAKE_RESULT;
            case FURNACE -> SoundEvents.BLOCK_FURNACE_FIRE_CRACKLE;
            case HAY, TARGET, FIELD, WORKBENCH, FLETCHING, ARTISAN_TABLE, DRYING_RACK -> station.getSoundGroup().getHitSound();
        };
    }
}

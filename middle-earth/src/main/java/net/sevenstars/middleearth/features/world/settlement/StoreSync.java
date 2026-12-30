package net.sevenstars.middleearth.features.world.settlement;

import net.minecraft.block.BlockState;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.enums.ChestType;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.sevenstars.middleearth.features.npcs.routine.RoutineStores;
import net.sevenstars.middleearth.features.npcs.routine.StoreView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.ListIterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Keeps a settlement's stores copy and its real stores in step. While the stores are loaded they are the truth:
 * changes the daily tick made to the copy are carried into them, up to ITEMS_PER_STEP items a step, and once none are
 * left the copy is recounted from them. Goods go first to crates already holding them, then to an empty crate meant for
 * them, then to chests, then to any empty crate whose goods allow them. Whole stacks made with components (a named
 * brew) go in as they are, so only into chests. What a store takes only part of moves on to the next store, and the
 * rest of a change some store took part of waits for the next step. Removals the stores can no longer cover are
 * dropped, and so are goods no store has room for.
 */
public final class StoreSync {
    public static final int ITEMS_PER_STEP = 256;
    private static final int MIN_GAP_TICKS = 100;
    // where goods go, in order: a crate holding them, an empty crate meant for them, a chest, any empty crate they suit
    private static final int RANKS = 4;
    private static final Map<UUID, Integer> LAST_SYNC = new HashMap<>();

    private StoreSync() {}

    public static void clear() {
        LAST_SYNC.clear();
    }

    /** Syncs unless this settlement synced in the last 5 seconds. */
    public static void maybeSync(ServerWorld world, SettlementRecord record) {
        int now = world.getServer().getTicks();
        Integer last = LAST_SYNC.get(record.id());
        if (last != null && now - last < MIN_GAP_TICKS)
            return;
        LAST_SYNC.put(record.id(), now);
        if (sync(world, record))
            Settlements.markChanged(world, record);
    }

    /** Returns false, doing nothing, unless every store's chunk is loaded. */
    public static boolean sync(ServerWorld world, SettlementRecord record) {
        SettlementEconomy economy = record.economy();
        if (economy == null || record.storeChests().isEmpty())
            return false;
        for (BlockPos pos : record.storeChests())
            if (!world.isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4))
                return false;
        List<StoreView> stores = stores(world, record, incoming(economy));
        int budget = ITEMS_PER_STEP;
        for (Identifier id : new ArrayList<>(economy.pending.keySet())) {
            if (budget <= 0)
                break;
            int delta = economy.pending.get(id);
            Item item = Registries.ITEM.containsId(id) ? Registries.ITEM.get(id) : null;
            if (item != null) {
                int wanted = Math.min(Math.abs(delta), budget);
                int done = delta < 0 ? remove(stores, item, wanted) : insert(stores, new ItemStack(item), wanted);
                budget -= done;
                if (delta < 0 ? done == wanted && wanted < -delta : done > 0 && done < delta) {
                    economy.pending.put(id, delta < 0 ? delta + done : delta - done);
                    continue;
                }
            }
            economy.pending.remove(id);
        }
        insertLots(stores, economy.work.lots(), budget);
        if (economy.pending.isEmpty() && economy.work.lots().isEmpty()) {
            economy.stores.clear();
            for (StoreView store : stores)
                store.forEachHeld((stack, count) -> economy.stores.merge(Registries.ITEM.getId(stack.getItem()), count, Integer::sum));
        }
        return true;
    }

    // Everything about to be put away, so an empty crate waits for its own goods while they are among it
    private static Set<Item> incoming(SettlementEconomy economy) {
        Set<Item> incoming = new HashSet<>();
        economy.pending.forEach((id, delta) -> {
            if (delta > 0 && Registries.ITEM.containsId(id))
                incoming.add(Registries.ITEM.get(id));
        });
        for (SettlementWork.Lot lot : economy.work.lots())
            incoming.add(lot.stack().getItem());
        return incoming;
    }

    // Both halves of a double chest give the same inventory, so only the first half seen is kept; a player's own block is no store
    private static List<StoreView> stores(ServerWorld world, SettlementRecord record, Set<Item> incoming) {
        List<StoreView> stores = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        for (BlockPos pos : record.storeChests()) {
            BlockState state = world.getBlockState(pos);
            if (state.getBlock() instanceof ChestBlock && state.get(ChestBlock.CHEST_TYPE) != ChestType.SINGLE
                    && seen.contains(pos.offset(ChestBlock.getFacing(state))))
                continue;
            seen.add(pos);
            if (RoutineStores.isPlayersOwn(world, pos))
                continue;
            RoutineStores.rollLoot(world, pos);
            StoreView store = RoutineStores.storeAt(world, pos, record.goodsAt(pos), incoming);
            if (store != null)
                stores.add(store);
        }
        return stores;
    }

    private static int remove(List<StoreView> stores, Item item, int count) {
        int removed = 0;
        for (StoreView store : stores) {
            if (removed >= count)
                break;
            removed += store.takeUpTo(item, count - removed);
        }
        return removed;
    }

    private static void insertLots(List<StoreView> stores, List<SettlementWork.Lot> lots, int budget) {
        for (ListIterator<SettlementWork.Lot> it = lots.listIterator(); it.hasNext() && budget > 0; ) {
            SettlementWork.Lot lot = it.next();
            int wanted = Math.min(lot.count(), budget);
            int done = insert(stores, lot.stack(), wanted);
            budget -= done;
            if (done > 0 && done < lot.count())
                it.set(new SettlementWork.Lot(lot.stack(), lot.count() - done));
            else
                it.remove();
        }
    }

    // Each store takes what it can and passes the rest on
    private static int insert(List<StoreView> stores, ItemStack template, int count) {
        int added = 0;
        for (int rank = 0; rank < RANKS && added < count; rank++)
            for (StoreView store : stores) {
                if (added >= count)
                    break;
                if (rank(store, template.getItem()) == rank)
                    added += store.insert(template, count - added);
            }
        return added;
    }

    private static int rank(StoreView store, Item item) {
        if (!(store instanceof StoreView.Box box))
            return 2;
        if (box.count(item) > 0)
            return 0;
        return box.goods().preferredItem() == item ? 1 : 3;
    }
}

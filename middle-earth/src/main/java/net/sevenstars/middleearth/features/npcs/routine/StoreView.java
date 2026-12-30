package net.sevenstars.middleearth.features.npcs.routine;

import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.sevenstars.middleearth.features.storage.goods.GoodsBoxes;
import org.jetbrains.annotations.Nullable;

import java.util.Set;
import java.util.function.ObjIntConsumer;
import java.util.function.Predicate;

/**
 * One store as NPCs and the settlement's store sync see it, made fresh for each use. A chest, barrel or sack is read
 * slot by slot; a goods crate or basket only through GoodsBoxes, so its own rules (one plain item, its capacity) hold.
 */
public sealed interface StoreView permits StoreView.Slots, StoreView.Box {
    /** Each kind of goods held, as a stack showing it and the count of it, read only. */
    void forEachHeld(ObjIntConsumer<ItemStack> visitor);

    int count(Item item);

    /** How many held items the predicate wants. */
    int countWhere(Predicate<ItemStack> wanted);

    /** Takes out up to count of the item, returning how many came out. */
    int takeUpTo(Item item, int count);

    /** One item the predicate wants, or null when there is none. */
    @Nullable Item takeFirst(Predicate<ItemStack> wanted);

    /** Whether some of the stack would go in. */
    boolean hasRoomFor(ItemStack stack);

    /** Puts in up to count copies of the stack, returning how many went in. */
    int insert(ItemStack stack, int count);

    /** All or nothing, since someone else may have got there first. */
    default boolean take(Item item, int count) {
        return count(item) >= count && takeUpTo(item, count) == count;
    }

    /** What is left of the stack after putting as much of it in as fits. */
    default ItemStack deposit(ItemStack stack) {
        int put = insert(stack, stack.getCount());
        return put >= stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - put);
    }

    record Slots(Inventory inventory) implements StoreView {
        @Override
        public void forEachHeld(ObjIntConsumer<ItemStack> visitor) {
            for (int slot = 0; slot < inventory.size(); slot++) {
                ItemStack stack = inventory.getStack(slot);
                if (!stack.isEmpty())
                    visitor.accept(stack, stack.getCount());
            }
        }

        @Override
        public int count(Item item) {
            return inventory.count(item);
        }

        @Override
        public int countWhere(Predicate<ItemStack> wanted) {
            int found = 0;
            for (int slot = 0; slot < inventory.size(); slot++) {
                ItemStack stack = inventory.getStack(slot);
                if (!stack.isEmpty() && wanted.test(stack))
                    found += stack.getCount();
            }
            return found;
        }

        @Override
        public int takeUpTo(Item item, int count) {
            int taken = 0;
            for (int slot = 0; slot < inventory.size() && taken < count; slot++)
                if (inventory.getStack(slot).isOf(item))
                    taken += inventory.removeStack(slot, count - taken).getCount();
            if (taken > 0)
                inventory.markDirty();
            return taken;
        }

        @Override
        public @Nullable Item takeFirst(Predicate<ItemStack> wanted) {
            for (int slot = 0; slot < inventory.size(); slot++) {
                ItemStack stack = inventory.getStack(slot);
                if (wanted.test(stack)) {
                    Item taken = stack.getItem();
                    inventory.removeStack(slot, 1);
                    inventory.markDirty();
                    return taken;
                }
            }
            return null;
        }

        @Override
        public boolean hasRoomFor(ItemStack stack) {
            return RoutineStores.hasRoomFor(inventory, stack);
        }

        // Tops up only stacks that match exactly, so plain goods never merge into a named brew, then fills free slots
        @Override
        public int insert(ItemStack stack, int count) {
            int added = 0;
            int max = Math.min(stack.getMaxCount(), inventory.getMaxCount(stack));
            for (int slot = 0; slot < inventory.size() && added < count; slot++) {
                ItemStack held = inventory.getStack(slot);
                if (held.isEmpty() && inventory.isValid(slot, stack)) {
                    int put = Math.min(max, count - added);
                    inventory.setStack(slot, stack.copyWithCount(put));
                    added += put;
                } else if (ItemStack.areItemsAndComponentsEqual(held, stack) && held.getCount() < max) {
                    int put = Math.min(max - held.getCount(), count - added);
                    held.increment(put);
                    added += put;
                }
            }
            if (added > 0)
                inventory.markDirty();
            return added;
        }
    }

    /**
     * A goods box. An empty one may be started only with an item its store's goods allow, and while other goods that
     * are coming in include the template's own item, only with that one.
     */
    record Box(ServerWorld world, BlockPos pos, StoreGoods goods, Set<Item> incoming) implements StoreView {
        @Override
        public void forEachHeld(ObjIntConsumer<ItemStack> visitor) {
            GoodsBoxes.contents(world, pos).ifPresent(held -> visitor.accept(held.item().getDefaultStack(), held.count()));
        }

        @Override
        public int count(Item item) {
            return GoodsBoxes.contents(world, pos).filter(held -> held.item() == item).map(GoodsBoxes.ItemCount::count).orElse(0);
        }

        @Override
        public int countWhere(Predicate<ItemStack> wanted) {
            return GoodsBoxes.contents(world, pos).filter(held -> wanted.test(held.item().getDefaultStack()))
                    .map(GoodsBoxes.ItemCount::count).orElse(0);
        }

        // A box gives at most one stack a call
        @Override
        public int takeUpTo(Item item, int count) {
            int taken = 0;
            while (taken < count && count(item) > 0) {
                int got = GoodsBoxes.take(world, pos, count - taken).getCount();
                if (got <= 0)
                    break;
                taken += got;
            }
            return taken;
        }

        @Override
        public @Nullable Item takeFirst(Predicate<ItemStack> wanted) {
            var held = GoodsBoxes.contents(world, pos);
            if (held.isEmpty() || !wanted.test(held.get().item().getDefaultStack()))
                return null;
            return GoodsBoxes.take(world, pos, 1).isEmpty() ? null : held.get().item();
        }

        @Override
        public boolean hasRoomFor(ItemStack stack) {
            return mayStart(stack.getItem()) && GoodsBoxes.roomFor(world, pos, stack) > 0;
        }

        @Override
        public int insert(ItemStack stack, int count) {
            return mayStart(stack.getItem()) ? GoodsBoxes.insert(world, pos, stack, count) : 0;
        }

        private boolean mayStart(Item item) {
            if (GoodsBoxes.contents(world, pos).isPresent())
                return true;
            if (!goods.allows(item))
                return false;
            Item preferred = goods.preferredItem();
            return preferred == null || preferred == item || !incoming.contains(preferred);
        }
    }
}

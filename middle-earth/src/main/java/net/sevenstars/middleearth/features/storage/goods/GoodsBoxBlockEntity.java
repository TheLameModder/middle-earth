package net.sevenstars.middleearth.features.storage.goods;

import net.fabricmc.fabric.api.blockview.v2.RenderDataBlockEntity;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleVariantStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.ItemScatterer;
import net.minecraft.util.math.BlockPos;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.storage.StorageBlockEntities;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * A goods box's contents: one item, with only its default components, and a count up to the box's capacity. The
 * contents are a Fabric single-variant storage, so hoppers and pipes, players and settlements all go through the one
 * set of rules. Every change is saved; clients are sent an update only when the item or the shown fill step changes,
 * and they rebuild the chunk mesh from the (item, step) render data.
 */
public class GoodsBoxBlockEntity extends BlockEntity implements RenderDataBlockEntity {
    /** The saved key of the item a box holds, which the template scan also reads. */
    public static final String ITEM_KEY = "item";
    private static final String LANG = "message." + MiddleEarth.MOD_ID + ".goods_box.";
    // a second use within this many ticks of putting goods in puts in every matching stack the player carries
    private static final int DOUBLE_USE_TICKS = 10;
    private static final AtomicBoolean UNKNOWN_ITEM_LOGGED = new AtomicBoolean();

    /** What the client draws: the item, the fill step (1 and up) and whether the goods lie as single items. */
    public record Shown(Item item, int step, boolean asItems) {
    }

    private final Contents contents = new Contents();
    private @Nullable Shown shown;
    private long lastUseTick = Long.MIN_VALUE;
    private @Nullable UUID lastUser;
    private @Nullable Item lastGoods;

    public GoodsBoxBlockEntity(BlockPos pos, BlockState state) {
        super(StorageBlockEntities.GOODS_BOX, pos, state);
    }

    public GoodsBoxBlock.Kind kind() {
        return getCachedState().getBlock() instanceof GoodsBoxBlock box ? box.kind() : GoodsBoxBlock.Kind.CRATE;
    }

    /** The Transfer API view of the contents, for hoppers and other automation. */
    public SingleVariantStorage<ItemVariant> storage() {
        return contents;
    }

    public boolean isEmpty() {
        return contents.isResourceBlank() || contents.amount <= 0;
    }

    public Item item() {
        return contents.variant.getItem();
    }

    public int count() {
        return (int) contents.amount;
    }

    public int capacity() {
        return isEmpty() ? 0 : contents.capacityOf();
    }

    public int comparatorLevel() {
        return isEmpty() ? 0 : GoodsBoxRules.comparator(count(), capacity());
    }

    /** Why this box won't take the stack, or null when it will. */
    public @Nullable Text refusal(ItemStack stack) {
        if (!stack.isIn(kind().storable()) || stack.getMaxCount() <= 1) return Text.translatable(LANG + "not_storable");
        if (!stack.getComponentChanges().isEmpty()) return Text.translatable(LANG + "plain_only");
        if (!isEmpty() && !stack.isOf(item())) return Text.translatable(LANG + "holds_only", item().getName());
        if (count() >= capacity() && !isEmpty()) return Text.translatable(LANG + "full");
        return null;
    }

    /** How many of the stack would go in, changing nothing. */
    public int roomFor(ItemStack stack) {
        if (stack.isEmpty() || refusal(stack) != null) return 0;
        return Math.max(0, GoodsBoxRules.capacity(kind().stacks(), stack.getMaxCount()) - count());
    }

    /** Puts in as much of the stack as fits, returning how many went in. Server thread only. */
    public int insert(ItemStack stack, int count) {
        if (stack.isEmpty() || count <= 0 || refusal(stack) != null) return 0;
        try (Transaction transaction = Transaction.openOuter()) {
            long moved = contents.insert(ItemVariant.of(stack), count, transaction);
            transaction.commit();
            return (int) moved;
        }
    }

    /** Takes out up to count items, at most one stack. Server thread only. */
    public ItemStack take(int count) {
        if (isEmpty() || count <= 0) return ItemStack.EMPTY;
        ItemVariant variant = contents.variant;
        int wanted = Math.min(count, variant.getItem().getMaxCount());
        try (Transaction transaction = Transaction.openOuter()) {
            long moved = contents.extract(variant, wanted, transaction);
            transaction.commit();
            return moved <= 0 ? ItemStack.EMPTY : variant.toStack((int) moved);
        }
    }

    void putIn(ServerPlayerEntity player, Hand hand) {
        ItemStack held = player.getStackInHand(hand);
        Text refused = refusal(held);
        if (refused != null) {
            player.sendMessage(refused, true);
            return;
        }
        Item goods = held.getItem();
        boolean again = isRepeatPutIn(player, goods);
        rememberPutIn(player, goods);
        held.decrement(insert(held, held.getCount()));
        if (again) putInAllOf(player.getInventory(), goods);
    }

    /** An empty hand takes goods out, unless it follows a put-in so closely that it is the second of a double use. */
    void useEmptyHanded(ServerPlayerEntity player, boolean one) {
        if (lastGoods != null && isRepeatPutIn(player, lastGoods)) {
            putInAllOf(player.getInventory(), lastGoods);
            lastUser = null;
            return;
        }
        takeOut(player, one);
    }

    private boolean isRepeatPutIn(ServerPlayerEntity player, Item goods) {
        long now = world == null ? 0 : world.getTime();
        return player.getUuid().equals(lastUser) && goods == lastGoods && now - lastUseTick <= DOUBLE_USE_TICKS;
    }

    private void rememberPutIn(ServerPlayerEntity player, Item goods) {
        lastUser = player.getUuid();
        lastGoods = goods;
        lastUseTick = world == null ? 0 : world.getTime();
    }

    private void putInAllOf(PlayerInventory inventory, Item goods) {
        for (int slot = 0; slot < inventory.size(); slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (!stack.isOf(goods) || refusal(stack) != null) continue;
            stack.decrement(insert(stack, stack.getCount()));
        }
    }

    void takeOut(ServerPlayerEntity player, boolean one) {
        ItemStack taken = take(one ? 1 : Integer.MAX_VALUE);
        if (!taken.isEmpty()) player.getInventory().offerOrDrop(taken);
    }

    @Override
    public void onBlockReplaced(BlockPos pos, BlockState oldState) {
        if (world == null || world.isClient()) return;
        // the contents spill as ordinary stacks, as a chest's do; the box is going, so nothing is synced
        int left = count();
        int stackSize = Math.max(1, item().getMaxCount());
        while (!isEmpty() && left > 0) {
            int size = Math.min(left, stackSize);
            ItemScatterer.spawn(world, pos.getX(), pos.getY(), pos.getZ(), contents.variant.toStack(size));
            left -= size;
        }
        contents.variant = ItemVariant.blank();
        contents.amount = 0;
    }

    @Override
    public @Nullable Object getRenderData() {
        return shown;
    }

    private @Nullable Shown computeShown() {
        if (isEmpty()) return null;
        Item goods = item();
        int step = GoodsBoxRules.step(count(), capacity(), kind().steps());
        if (shown != null && shown.item() == goods && shown.step() == step) return shown;
        boolean asItems = kind() == GoodsBoxBlock.Kind.BASKET || goods.getRegistryEntry().isIn(GoodsTags.SHOWN_AS_ITEMS);
        return new Shown(goods, step, asItems);
    }

    // saved on every change; the client hears of it only when what it draws changes
    private void changed() {
        markDirty();
        Shown next = computeShown();
        if (next == shown) return;
        shown = next;
        if (world != null && !world.isClient()) world.updateListeners(pos, getCachedState(), getCachedState(), Block.NOTIFY_LISTENERS);
    }

    @Override
    protected void writeData(WriteView view) {
        super.writeData(view);
        if (isEmpty()) return;
        view.put(ITEM_KEY, Registries.ITEM.getCodec(), item());
        view.putInt("count", count());
    }

    @Override
    protected void readData(ReadView view) {
        super.readData(view);
        int count = view.getInt("count", 0);
        Item goods = view.read(ITEM_KEY, Registries.ITEM.getCodec()).orElse(null);
        if (goods == null && count > 0 && UNKNOWN_ITEM_LOGGED.compareAndSet(false, true)) {
            MiddleEarth.LOGGER.logError("A goods box held an unknown item and was emptied");
        }
        if (goods == null || count <= 0) {
            contents.variant = ItemVariant.blank();
            contents.amount = 0;
        } else {
            contents.variant = ItemVariant.of(goods);
            contents.amount = Math.min(count, contents.getCapacity(contents.variant));
        }
        Shown next = computeShown();
        boolean redraw = next != shown;
        shown = next;
        // on the client an update means the fill changed: rebuild the section that draws it
        if (redraw && world != null && world.isClient()) world.updateListeners(pos, getCachedState(), getCachedState(), Block.NOTIFY_LISTENERS);
    }

    @Override
    public @Nullable Packet<ClientPlayPacketListener> toUpdatePacket() {
        return BlockEntityUpdateS2CPacket.create(this);
    }

    @Override
    public NbtCompound toInitialChunkDataNbt(RegistryWrapper.WrapperLookup registries) {
        return createComponentlessNbt(registries);
    }

    private final class Contents extends SingleVariantStorage<ItemVariant> {
        @Override
        protected ItemVariant getBlankVariant() {
            return ItemVariant.blank();
        }

        @Override
        protected long getCapacity(ItemVariant variant) {
            return GoodsBoxRules.capacity(kind().stacks(), variant.getItem().getMaxCount());
        }

        int capacityOf() {
            return (int) getCapacity(variant);
        }

        @Override
        protected boolean canInsert(ItemVariant variant) {
            return variant.getComponents().isEmpty() && variant.getItem().getMaxCount() > 1
                && variant.getRegistryEntry().isIn(kind().storable()) && (isResourceBlank() || variant.equals(this.variant));
        }

        @Override
        protected void onFinalCommit() {
            changed();
        }
    }
}

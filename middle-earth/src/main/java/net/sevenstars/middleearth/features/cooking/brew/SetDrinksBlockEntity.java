package net.sevenstars.middleearth.features.cooking.brew;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.inventory.Inventories;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.util.ItemScatterer;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.util.math.BlockPos;
import net.sevenstars.middleearth.common.food.TableEvents;
import net.sevenstars.middleearth.common.food.TablePlace;
import net.sevenstars.middleearth.features.cooking.CookingBlockEntities;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** The four vessels of a {@link SetDrinksBlock}, kept in step with its slot flags; a large vessel stands alone in slot 0. */
public class SetDrinksBlockEntity extends BlockEntity implements TablePlace {
    private final DefaultedList<ItemStack> vessels = DefaultedList.ofSize(4, ItemStack.EMPTY);

    public SetDrinksBlockEntity(BlockPos pos, BlockState state) {
        super(CookingBlockEntities.SET_DRINKS, pos, state);
    }

    public ItemStack get(int slot) {
        return vessels.get(slot);
    }

    public DefaultedList<ItemStack> vessels() {
        return vessels;
    }

    /** Puts or clears one vessel; the block goes once the last is taken. */
    public void put(int slot, ItemStack vessel) {
        vessels.set(slot, vessel);
        if (world == null) return;
        markDirty();
        BlockState state = getCachedState();
        boolean any = false;
        for (int i = 0; i < 4; i++) {
            state = state.with(SetDrinksBlock.SLOTS[i], !vessels.get(i).isEmpty());
            any |= !vessels.get(i).isEmpty();
        }
        state = state.with(SetDrinksBlock.LARGE, SetDrinksBlock.isLarge(vessels.get(0)));
        if (!any) world.removeBlock(pos, false);
        else {
            world.setBlockState(pos, state, Block.NOTIFY_ALL);
            world.updateListeners(pos, state, state, Block.NOTIFY_ALL);
        }
        if (world instanceof ServerWorld server) TableEvents.CHANGED.invoker().changed(server, pos);
    }

    @Override
    public List<ItemStack> tableDishes() {
        return List.of();
    }

    @Override
    public List<ItemStack> tableDrinks() {
        return vessels.stream().filter(vessel -> !vessel.isEmpty()).toList();
    }

    @Override
    public void clearTable() {
        // the vessels stay on the table once a meal is eaten
    }

    @Override
    public void tableTouched() {
        // drinks are never stamped or served from here
    }

    @Override
    public void onBlockReplaced(BlockPos pos, BlockState oldState) {
        if (world instanceof ServerWorld server) TableEvents.REMOVED.invoker().changed(server, pos);
        if (world != null) ItemScatterer.spawn(world, pos, vessels);
        vessels.clear();
    }

    @Override
    protected void writeData(WriteView view) {
        super.writeData(view);
        Inventories.writeData(view, vessels);
    }

    @Override
    protected void readData(ReadView view) {
        super.readData(view);
        vessels.clear();
        Inventories.readData(view, vessels);
    }

    @Nullable
    @Override
    public Packet<ClientPlayPacketListener> toUpdatePacket() {
        return BlockEntityUpdateS2CPacket.create(this);
    }

    @Override
    public NbtCompound toInitialChunkDataNbt(RegistryWrapper.WrapperLookup registries) {
        return createNbt(registries);
    }
}

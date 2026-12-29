package net.sevenstars.middleearth.features.cooking.bowl;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.util.math.BlockPos;
import net.sevenstars.middleearth.common.food.TableEvents;
import net.sevenstars.middleearth.common.food.TablePlace;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** What a set-down bowl holds: the empty bowl or the dish in it. */
public class SetBowlBlockEntity extends BlockEntity implements TablePlace {
    private ItemStack stack = ItemStack.EMPTY;

    public SetBowlBlockEntity(BlockPos pos, BlockState state) {
        super(Bowls.SET_BOWL_ENTITY, pos, state);
    }

    public ItemStack getStack() {
        return stack;
    }

    public void setStack(ItemStack stack) {
        this.stack = stack;
        markDirty();
        if (world != null && !world.isClient()) world.updateListeners(pos, getCachedState(), getCachedState(), Block.NOTIFY_LISTENERS);
        if (world instanceof ServerWorld server) TableEvents.CHANGED.invoker().changed(server, pos);
    }

    @Override
    public List<ItemStack> tableDishes() {
        return stack.isEmpty() || stack.isOf(Items.BOWL) ? List.of() : List.of(stack);
    }

    @Override
    public List<ItemStack> tableDrinks() {
        return List.of();
    }

    @Override
    public void clearTable() {
        setStack(new ItemStack(Items.BOWL));
    }

    @Override
    public void tableTouched() {
        markDirty();
        if (world != null) world.updateListeners(pos, getCachedState(), getCachedState(), Block.NOTIFY_LISTENERS);
    }

    @Override
    protected void writeData(WriteView view) {
        super.writeData(view);
        if (!stack.isEmpty()) view.put("dish", ItemStack.CODEC, stack);
    }

    @Override
    protected void readData(ReadView view) {
        super.readData(view);
        stack = view.read("dish", ItemStack.CODEC).orElse(ItemStack.EMPTY);
    }

    @Override
    public void onBlockReplaced(BlockPos pos, BlockState oldState) {
        if (world instanceof ServerWorld server) TableEvents.REMOVED.invoker().changed(server, pos);
        if (world != null && !stack.isEmpty()) Block.dropStack(world, pos, stack);
        super.onBlockReplaced(pos, oldState);
    }

    @Override
    public @Nullable Packet<ClientPlayPacketListener> toUpdatePacket() {
        return BlockEntityUpdateS2CPacket.create(this);
    }

    @Override
    public NbtCompound toInitialChunkDataNbt(RegistryWrapper.WrapperLookup registries) {
        return createNbt(registries);
    }
}

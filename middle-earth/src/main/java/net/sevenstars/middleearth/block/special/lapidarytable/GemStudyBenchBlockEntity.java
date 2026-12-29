package net.sevenstars.middleearth.block.special.lapidarytable;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.inventory.Inventories;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.util.ItemScatterer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import net.sevenstars.middleearth.block.registration.BlockEntityRegistryME;

/** Keeps the Gem Study Bench's paper and the raw gem left on its disc between visits. */
public class GemStudyBenchBlockEntity extends BlockEntity {
    /** The candle wick, in pixels with the bench facing north. */
    private static final double WICK_X = 8, WICK_Y = 18, WICK_Z = 13;
    private static final int FLAME_ONE_IN = 4;

    private final SimpleInventory paper = new SimpleInventory(1) {
        @Override
        public void markDirty() {
            super.markDirty();
            GemStudyBenchBlockEntity.this.markDirty();
        }
    };
    private ItemStack studyGem = ItemStack.EMPTY;
    private final TableUser users = new TableUser(this);

    public GemStudyBenchBlockEntity(BlockPos pos, BlockState state) {
        super(BlockEntityRegistryME.GEM_STUDY_BENCH, pos, state);
    }

    public Inventory getPaper() {
        return paper;
    }

    public TableUser users() {
        return users;
    }

    public ItemStack getStudyGem() {
        return studyGem;
    }

    /** Leaves a gem resting on the disc, where every nearby player can see it. */
    public void setStudyGem(ItemStack gem) {
        if (ItemStack.areEqual(gem, studyGem)) {
            return;
        }
        studyGem = gem.copyWithCount(Math.min(1, gem.getCount()));
        markDirty();
        if (world != null) {
            world.updateListeners(pos, getCachedState(), getCachedState(), Block.NOTIFY_LISTENERS);
        }
    }

    @Override
    public Packet<ClientPlayPacketListener> toUpdatePacket() {
        return BlockEntityUpdateS2CPacket.create(this);
    }

    @Override
    public NbtCompound toInitialChunkDataNbt(RegistryWrapper.WrapperLookup registries) {
        return createNbt(registries);
    }

    @Override
    public void onBlockReplaced(BlockPos pos, BlockState oldState) {
        if (world != null) {
            ItemScatterer.spawn(world, pos, paper);
            ItemScatterer.spawn(world, pos.getX(), pos.getY(), pos.getZ(), studyGem);
        }
    }

    @Override
    protected void writeData(WriteView view) {
        super.writeData(view);
        Inventories.writeData(view, paper.getHeldStacks());
        if (!studyGem.isEmpty()) {
            view.put("StudyGem", ItemStack.CODEC, studyGem);
        }
    }

    @Override
    protected void readData(ReadView view) {
        super.readData(view);
        paper.getHeldStacks().clear();
        Inventories.readData(view, paper.getHeldStacks());
        studyGem = view.read("StudyGem", ItemStack.CODEC).orElse(ItemStack.EMPTY);
    }

    /** The candle's flame. */
    public static void clientTick(World world, BlockPos pos, BlockState state, GemStudyBenchBlockEntity bench) {
        if (world.getRandom().nextInt(FLAME_ONE_IN) != 0) {
            return;
        }
        Direction facing = state.get(GemStudyBenchBlock.FACING);
        double lx = WICK_X / 16 - 0.5, lz = WICK_Z / 16 - 0.5;
        double x = switch (facing) {
            case EAST -> -lz;
            case SOUTH -> -lx;
            case WEST -> lz;
            default -> lx;
        };
        double z = switch (facing) {
            case EAST -> lx;
            case SOUTH -> -lz;
            case WEST -> -lx;
            default -> lz;
        };
        world.addParticleClient(ParticleTypes.SMALL_FLAME, pos.getX() + 0.5 + x, pos.getY() + WICK_Y / 16,
            pos.getZ() + 0.5 + z, 0, 0, 0);
    }
}

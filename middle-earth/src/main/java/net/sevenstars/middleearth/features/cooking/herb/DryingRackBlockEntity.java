package net.sevenstars.middleearth.features.cooking.herb;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.property.Properties;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.config.GameplayConfigME;
import net.sevenstars.middleearth.features.curing.Cure;
import net.sevenstars.middleearth.features.curing.DryingClimate;
import net.sevenstars.middleearth.features.curing.Salting;
import net.sevenstars.middleearth.features.meals.MealShare;
import net.sevenstars.middleearth.features.smithing.block.coalforge.CoalForgeBlock;
import org.jetbrains.annotations.Nullable;

/**
 * Up to four bunches drying on a rack: fresh herbs and sprouted barley (see {@link Drying}), and salted meat and fish
 * curing (see {@link Cure}). A bunch dries in a set time in open air (see {@link GameplayConfigME#DRYING_SECONDS}; meat and
 * fish take {@link GameplayConfigME#CURING_TIME_FACTOR} times as long), four times as fast over a lit fire up to four
 * blocks below (with only air between), faster or slower with the land's climate ({@link DryingClimate}), and not at all
 * while rain falls on it; then it turns into its dried item, or its smoked one if most of the drying was in smoke.
 * The client is told only when a bunch's look steps on (four stages, fresh to dry). Hanging and taking are public for
 * any curer (a settlement curer as well as a player's click).
 */
public class DryingRackBlockEntity extends BlockEntity {
    public static final int SLOTS = 4, STEP = 20, STAGES = 4, SMOKE_REACH = 4, SMOKE_RATE = 4;
    private static final String LANG = "message." + MiddleEarth.MOD_ID + ".drying_rack.";
    private final ItemStack[] bunches = new ItemStack[SLOTS];
    private final int[] dried = new int[SLOTS];
    private final int[] smoke = new int[SLOTS];   // the part of dried[] done in smoke
    // each slot's hung look, worked out again only when its item changes
    private final Item[] lookFor = new Item[SLOTS];
    private final String[][] looks = new String[SLOTS][];

    public DryingRackBlockEntity(BlockPos pos, BlockState state) {
        super(HerbBlocks.DRYING_RACK_ENTITY, pos, state);
        java.util.Arrays.fill(bunches, ItemStack.EMPTY);
    }

    private static int dryTicks() {
        return GameplayConfigME.DRYING_SECONDS * 20;
    }

    // herbs and barley dry in the base time, meat and fish cure in a multiple of it
    private static int totalTicks(ItemStack stack) {
        return Drying.of(stack.getItem()) != null ? dryTicks() : dryTicks() * GameplayConfigME.CURING_TIME_FACTOR;
    }

    public ItemStack bunch(int slot) {
        return bunches[slot];
    }

    /** How dry the bunch in {@code slot} looks: 0 fresh .. STAGES - 1 dry. */
    public int stage(int slot) {
        ItemStack stack = bunches[slot];
        if (stack.isEmpty()) return 0;
        String[] look = look(slot);
        if (look != null && look[1] != null) return STAGES - 1;
        return Math.min(STAGES - 2, dried[slot] * (STAGES - 1) / totalTicks(stack));
    }

    /** The hung look of the bunch in {@code slot} and its fixed stage once dry (null while drying); null if it has none. */
    public @Nullable String[] look(int slot) {
        Item item = bunches[slot].isEmpty() ? null : bunches[slot].getItem();
        if (item != lookFor[slot] && world != null) {
            lookFor[slot] = item;
            looks[slot] = item == null ? null : lookOf(world, item);
        }
        return item == lookFor[slot] ? looks[slot] : null;
    }

    private static @Nullable String[] lookOf(World world, Item item) {
        String herb = Drying.look(item);
        return herb != null ? new String[]{herb, Drying.driedStage(item)} : Cure.look(world, item);
    }

    // still drying or curing, not yet turned into its dried item; meat and fish cure only when salted, however they got here
    private boolean drying(int slot) {
        String[] look = look(slot);
        if (look == null || look[1] != null) return false;
        ItemStack stack = bunches[slot];
        return Drying.of(stack.getItem()) != null || Salting.isSalted(stack);
    }

    /** What hanging a bunch did. */
    public enum Hang { HUNG, NOT_HANGABLE, SALT_FIRST, FULL }

    /** A player hangs one from the stack in hand; true when the click was used (a reminder to salt counts). */
    public boolean hang(World world, PlayerEntity player, ItemStack stack) {
        Hang hung = hang(world, player.isCreative() ? stack.copy() : stack);
        if (!world.isClient() && (hung == Hang.SALT_FIRST || hung == Hang.FULL)) {
            player.sendMessage(Text.translatable(LANG + (hung == Hang.FULL ? "full" : "salt_first")), true);
        }
        return hung == Hang.HUNG || hung == Hang.SALT_FIRST;
    }

    /**
     * Hangs one from the stack in the first free slot, taking it from the stack: a herb or sprouted barley, or meat and
     * fish once salted. The rack changes only on the server, so a client can ask the same question.
     */
    public Hang hang(World world, ItemStack stack) {
        if (MealShare.partEaten(stack)) return Hang.NOT_HANGABLE;
        if (Drying.of(stack.getItem()) == null) {
            if (Cure.of(world, stack.getItem()) == null) return Hang.NOT_HANGABLE;
            if (!Salting.isSalted(stack)) return Hang.SALT_FIRST;
        }
        int slot = -1;
        for (int i = 0; i < SLOTS && slot < 0; i++) if (bunches[i].isEmpty()) slot = i;
        if (slot < 0) return Hang.FULL;
        if (!world.isClient()) {
            bunches[slot] = stack.split(1);
            dried[slot] = 0;
            smoke[slot] = 0;
            world.playSound(null, pos, SoundEvents.BLOCK_AZALEA_LEAVES_PLACE, SoundCategory.BLOCKS, 0.7F, 1.2F);
            changed();
        }
        return Hang.HUNG;
    }

    /** Takes the bunch nearest where the rack was clicked. */
    public boolean take(World world, PlayerEntity player, Vec3d hit) {
        int slot = nearest(hit);
        if (slot < 0) return false;
        if (!world.isClient()) player.getInventory().offerOrDrop(take(slot));
        return true;
    }

    /** Takes the bunch in {@code slot} off the rack, dried or not, for the taker to put away; EMPTY when none. Server side. */
    public ItemStack take(int slot) {
        ItemStack taken = bunches[slot];
        if (taken.isEmpty()) return ItemStack.EMPTY;
        bunches[slot] = ItemStack.EMPTY;
        dried[slot] = 0;
        smoke[slot] = 0;
        if (world != null) world.playSound(null, pos, SoundEvents.BLOCK_AZALEA_LEAVES_BREAK, SoundCategory.BLOCKS, 0.7F, 1.2F);
        changed();
        return taken;
    }

    /** A bunch in {@code slot} that has finished drying or curing. */
    public boolean ready(int slot) {
        return !bunches[slot].isEmpty() && !drying(slot);
    }

    // slots run west to east along the pole as drawn facing north (x = 3, 6.4, 9.8, 13.2 px)
    private int nearest(Vec3d hit) {
        Direction facing = getCachedState().get(DryingRackBlock.FACING);
        double local = facing.getAxis() == Direction.Axis.Z ? hit.x - pos.getX() : hit.z - pos.getZ();
        if (facing == Direction.SOUTH || facing == Direction.WEST) local = 1 - local;
        int best = -1;
        double bestDist = Double.MAX_VALUE;
        for (int i = 0; i < SLOTS; i++) {
            if (bunches[i].isEmpty()) continue;
            double d = Math.abs(slotX(i) - local);
            if (d < bestDist) {
                bestDist = d;
                best = i;
            }
        }
        return best;
    }

    public static float slotX(int slot) {
        return (3F + slot * 3.4F) / 16F;
    }

    void tick(ServerWorld world) {
        if (world.getTime() % STEP != 0) return;
        boolean any = false;
        for (int i = 0; i < SLOTS; i++) any |= drying(i);
        if (!any || wet(world)) return;
        boolean smoky = smoked(world);
        int step = STEP * (smoky ? SMOKE_RATE : 1) * DryingClimate.percent(world, pos) / DryingClimate.NORMAL;
        boolean show = false;
        for (int i = 0; i < SLOTS; i++) {
            if (!drying(i)) continue;
            int before = stage(i);
            dried[i] += step;
            if (smoky) smoke[i] += step;
            int total = totalTicks(bunches[i]);
            if (dried[i] >= total) {
                bunches[i] = finished(world, bunches[i], smoke[i] * 2 >= total);
                dried[i] = 0;
                smoke[i] = 0;
                show = true;
            }
            show |= stage(i) != before;
        }
        if (show) changed();
        else markDirty();
    }

    private static ItemStack finished(World world, ItemStack fresh, boolean smoky) {
        Drying drying = Drying.of(fresh.getItem());
        if (drying != null) return new ItemStack(smoky ? drying.smoked() : drying.dried());
        Cure cure = Cure.of(world, fresh.getItem());
        if (cure == null) return fresh;
        return (smoky ? cure.smoked() : cure.air()).copy();
    }

    // rain or snow falling on the rack
    private boolean wet(World world) {
        return world.isRaining() && world.isSkyVisible(pos)
                && world.getBiome(pos).value().getPrecipitation(pos, world.getSeaLevel()) != net.minecraft.world.biome.Biome.Precipitation.NONE;
    }

    // a lit fire below, with nothing but air between it and the rack
    private boolean smoked(World world) {
        for (int down = 1; down <= SMOKE_REACH; down++) {
            BlockPos at = pos.down(down);
            BlockState state = world.getBlockState(at);
            if (isLitFire(state)) return true;
            if (!state.isAir()) return false;
        }
        return false;
    }

    // fires, campfires, coal forges and spits, and ME's braziers, bonfires and fire bowls; not candles, lamps or redstone
    private static boolean isLitFire(BlockState state) {
        if (state.isIn(BlockTags.FIRE)) return true;
        if (state.contains(CoalForgeBlock.FIRE)) return state.get(CoalForgeBlock.FIRE) == CoalForgeBlock.Fire.LIT;
        boolean fire = state.isIn(BlockTags.CAMPFIRES) || state.getBlock() instanceof net.sevenstars.middleearth.block.special.fireBlocks.AbstractToggleableFireBlock;
        return fire && state.contains(Properties.LIT) && state.get(Properties.LIT);
    }

    public void changed() {
        markDirty();
        if (world != null && !world.isClient()) world.updateListeners(pos, getCachedState(), getCachedState(), Block.NOTIFY_LISTENERS);
    }

    @Override
    protected void writeData(WriteView view) {
        super.writeData(view);
        for (int i = 0; i < SLOTS; i++) {
            if (!bunches[i].isEmpty()) view.put("bunch" + i, ItemStack.CODEC, bunches[i]);
            view.putInt("dried" + i, dried[i]);
            view.putInt("smoke" + i, smoke[i]);
        }
    }

    @Override
    protected void readData(ReadView view) {
        super.readData(view);
        for (int i = 0; i < SLOTS; i++) {
            bunches[i] = view.read("bunch" + i, ItemStack.CODEC).orElse(ItemStack.EMPTY);
            dried[i] = view.getInt("dried" + i, 0);
            smoke[i] = view.getInt("smoke" + i, 0);
        }
    }

    @Override
    public void onBlockReplaced(BlockPos pos, BlockState oldState) {
        if (world != null) for (ItemStack stack : bunches) if (!stack.isEmpty()) Block.dropStack(world, pos, stack);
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

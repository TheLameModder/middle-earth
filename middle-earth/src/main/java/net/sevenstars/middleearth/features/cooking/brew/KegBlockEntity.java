package net.sevenstars.middleearth.features.cooking.brew;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.component.ComponentMap;
import net.minecraft.component.ComponentsAccess;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.cooking.CookingBlockEntities;
import net.sevenstars.middleearth.features.cooking.cheese.Cheese;
import net.sevenstars.middleearth.features.cooking.cheese.CheeseCurdItem;
import net.sevenstars.middleearth.item.DataComponentTypesME;
import net.sevenstars.middleearth.wheel.HudView;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * A keg's brew. Bases go in while it is empty or still fermenting the same brew; it ferments for the brew's time
 * (only while loaded), then ages by the game clock, so it keeps aging anywhere, even picked up. Drinks are drawn into
 * empty vessels once it ages. Signing gives the brew a name, its artisan and the biome it was signed in. Pouring,
 * drawing and signing are public for any brewer (a settlement brewer as well as a player's click).
 */
public class KegBlockEntity extends BlockEntity {
    private static final String LANG = "message." + MiddleEarth.MOD_ID + ".keg.", HUD = "hud." + MiddleEarth.MOD_ID + ".keg.";

    private @Nullable Identifier brew;
    private int servings, fermented;
    private long agingSince = -1;
    private Optional<String> name = Optional.empty(), artisan = Optional.empty(), origin = Optional.empty(), grapes = Optional.empty();
    // the wood its staves were made of, for Dorwinion's mulberry kegs
    private Optional<Identifier> wood = Optional.empty();

    public KegBlockEntity(BlockPos pos, BlockState state) {
        super(CookingBlockEntities.KEG, pos, state);
    }

    public int capacity() {
        return getCachedState().getBlock() instanceof KegBlock keg ? keg.capacity : 12;
    }

    public @Nullable KegContents contents() {
        return brew == null ? null : new KegContents(brew, servings, fermented, agingSince, name, artisan, origin, grapes);
    }

    private void set(@Nullable KegContents contents) {
        brew = contents == null ? null : contents.brew();
        servings = contents == null ? 0 : contents.servings();
        fermented = contents == null ? 0 : contents.fermented();
        agingSince = contents == null ? -1 : contents.agingSince();
        name = contents == null ? Optional.empty() : contents.name();
        artisan = contents == null ? Optional.empty() : contents.artisan();
        origin = contents == null ? Optional.empty() : contents.origin();
        grapes = contents == null ? Optional.empty() : contents.grapes();
    }

    public boolean aging() {
        return brew != null && agingSince >= 0;
    }

    public boolean fermenting() {
        return brew != null && agingSince < 0;
    }

    public @Nullable Identifier brew() {
        return brew;
    }

    /** A click with a base, an empty vessel or nothing useful; true when the keg took it. Server side only. */
    boolean click(PlayerEntity player, ItemStack held) {
        if (world == null) return false;
        ItemStack from = player.isCreative() ? held.copy() : held;
        if (isBase(held)) {
            ItemStack left = emptied(held);
            String refusal = pour(from);
            if (refusal != null) return message(player, refusal);
            give(player, left);
            return true;
        }
        if (held.getItem() instanceof DrinkVesselItem && !DrinkVesselItem.isFull(held)) {
            String refusal = drawRefusal();
            if (refusal != null) return message(player, refusal);
            give(player, draw(from));
            return true;
        }
        return false;
    }

    private static void give(PlayerEntity player, ItemStack stack) {
        if (!stack.isEmpty() && !player.getInventory().insertStack(stack)) player.dropItem(stack, false);
    }

    /** A base that pours into a keg: a bottle, bucket or curd from the pot carrying its brew. */
    public static boolean isBase(ItemStack stack) {
        return stack.getItem() instanceof BrewBaseItem && stack.contains(DataComponentTypesME.BREW);
    }

    /** What a base leaves once poured: its bottle or bucket, nothing for a curd. */
    public static ItemStack emptied(ItemStack base) {
        if (!(base.getItem() instanceof BrewBaseItem baseItem) || base.getItem() instanceof CheeseCurdItem) return ItemStack.EMPTY;
        return new ItemStack(baseItem.servings > 1 ? Items.BUCKET : Items.GLASS_BOTTLE);
    }

    /**
     * Pours one base from the stack in, taking it from the stack: null when it went in, otherwise why not (a message
     * key's last part). It goes in while the keg is empty or still fermenting the same brew. Server side.
     */
    public @Nullable String pour(ItemStack bases) {
        if (world == null || !isBase(bases)) return "other_brew";
        BrewBaseItem baseItem = (BrewBaseItem) bases.getItem();
        BrewContents base = bases.get(DataComponentTypesME.BREW);
        if (Brew.isHot(world, base.brew())) return "hot";
        if (aging()) return "aging";
        Identifier poured = Dorwinion.resolve(bases, base.brew(), wood);
        if (brew != null && !brew.equals(poured)) return "other_brew";
        if (servings + baseItem.servings > capacity()) return "full";
        // a regional wine keeps its grapes' region while every pouring shares it
        Optional<String> region = Dorwinion.regional(poured) ? Optional.ofNullable(bases.get(Dorwinion.GRAPES)) : Optional.empty();
        grapes = brew == null ? region : grapes.isPresent() && region.isPresent()
            ? Optional.ofNullable(GrapeRegions.common(List.of(grapes.get(), region.get()))) : Optional.empty();
        brew = poured;
        servings += baseItem.servings;
        bases.decrement(1);
        changed(SoundEvents.ITEM_BUCKET_EMPTY);
        return null;
    }

    /** Why no drink can be drawn now (a message key's last part), or null when one can. */
    public @Nullable String drawRefusal() {
        if (brew == null || world == null) return "empty";
        if (Cheese.isCheese(world, brew)) return "cheese";
        return aging() ? null : "fermenting";
    }

    /**
     * Draws one serving into an empty drinking vessel taken from the stack: the filled drink, or EMPTY when none can be
     * drawn. Server side.
     */
    public ItemStack draw(ItemStack vessels) {
        if (drawRefusal() != null || !(vessels.getItem() instanceof DrinkVesselItem) || DrinkVesselItem.isFull(vessels)) {
            return ItemStack.EMPTY;
        }
        ItemStack drink = DrinkVesselItem.fill(vessels, world, contents().drink(world.getTime()));
        vessels.decrement(1);
        if (--servings <= 0) set(null);
        changed(SoundEvents.ITEM_BOTTLE_FILL);
        return drink;
    }

    /** True when it holds a cheese, which comes out by the wheel to an empty hand. */
    public boolean holdsCheese() {
        return brew != null && world != null && Cheese.isCheese(world, brew);
    }

    /** An empty-handed click on a cheese keg: a wheel once it ages. Server side only. */
    void takeWheel(PlayerEntity player) {
        if (world == null || brew == null) return;
        if (!aging()) {
            message(player, "fermenting");
            return;
        }
        player.getInventory().offerOrDrop(Cheese.wheel(world, contents().drink(world.getTime())));
        servings -= Cheese.CURD_SERVINGS;
        if (servings <= 0) set(null);
        changed(SoundEvents.BLOCK_WOOL_BREAK);
    }

    private boolean message(PlayerEntity player, String key) {
        player.sendMessage(Text.translatable(LANG + key), true);
        return false;
    }

    /** A player signs the brew; false when there is nothing in it to sign. */
    public boolean sign(PlayerEntity player, String brewName) {
        return sign(player.getName().getString(), brewName);
    }

    /** Signs the brew with its maker's name (a player's or a settlement brewer's); false when there is nothing to sign. */
    public boolean sign(String maker, String brewName) {
        if (brew == null || world == null) return false;
        name = brewName.isBlank() ? Optional.empty() : Optional.of(brewName.strip());
        artisan = Optional.of(maker);
        origin = world.getBiome(pos).getKey().map(key -> "biome." + key.getValue().getNamespace() + "." + key.getValue().getPath());
        changed(SoundEvents.ITEM_BOOK_PAGE_TURN);
        return true;
    }

    /** Pours it all out. */
    public void empty() {
        set(null);
        changed(SoundEvents.ITEM_BUCKET_EMPTY);
    }

    private void changed(SoundEvent sound) {
        if (world == null) return;
        world.playSound(null, pos, sound, SoundCategory.BLOCKS, 0.6F, 1.0F);
        sync();
    }

    private void sync() {
        markDirty();
        if (world != null && !world.isClient()) world.updateListeners(pos, getCachedState(), getCachedState(), Block.NOTIFY_LISTENERS);
    }

    void tick(ServerWorld world) {
        if (!fermenting()) return;
        Brew entry = Brew.get(world, brew).orElse(null);
        if (entry == null) return;
        if (++fermented >= entry.ferment()) {
            agingSince = world.getTime();
            sync();
        } else markDirty();
    }

    /** The hover HUD: the brew and its servings, and fermenting progress or days aged. */
    public HudView hud() {
        if (brew == null || world == null) return new HudView(List.of(), List.of(), null, -1F, Text.translatable(HUD + "empty", capacity()));
        boolean cheese = Cheese.isCheese(world, brew);
        ItemStack shown = cheese ? Cheese.stamp(new ItemStack(Cheese.CURD, Math.max(1, servings / Cheese.CURD_SERVINGS)), world, BrewContents.base(brew))
            : BrewContents.stamp(new ItemStack(BrewItems.BASE_BOTTLE, servings), world, BrewContents.base(brew));
        if (cheese) return cheeseHud(shown);
        Text drink = name.<Text>map(Text::literal).orElseGet(() -> contents().drink(world.getTime()).drinkName());
        if (fermenting()) {
            float progress = Brew.get(world, brew).map(b -> Math.min(1F, fermented / (float) b.ferment())).orElse(-1F);
            return new HudView(List.of(shown), List.of(), null, progress, Text.translatable(HUD + "fermenting", drink, servings, capacity()));
        }
        // a brew drunk young is simply ready once fermented; it shows no days aged
        if (!Brew.get(world, brew).map(Brew::ages).orElse(true)) {
            Text ready = artisan.isPresent() ? Text.translatable(HUD + "ready_signed", drink, artisan.get(), servings)
                : Text.translatable(HUD + "ready", drink, servings);
            return new HudView(List.of(), List.of(shown), null, -1F, ready);
        }
        int days = contents().ageDays(world.getTime());
        Text text = artisan.isPresent() ? Text.translatable(HUD + "aging_signed", drink, days, artisan.get(), servings)
            : Text.translatable(HUD + "aging", drink, days, servings);
        return new HudView(List.of(), List.of(shown), null, -1F, text);
    }

    // the same as a brew's, counted in wheels
    private HudView cheeseHud(ItemStack shown) {
        int wheels = Math.max(1, servings / Cheese.CURD_SERVINGS), room = capacity() / Cheese.CURD_SERVINGS;
        Text cheese = name.<Text>map(Text::literal).orElseGet(() -> Brew.name(brew));
        if (fermenting()) {
            float progress = Brew.get(world, brew).map(b -> Math.min(1F, fermented / (float) b.ferment())).orElse(-1F);
            return new HudView(List.of(shown), List.of(), null, progress, Text.translatable(HUD + "cheese_fermenting", cheese, wheels, room));
        }
        int days = contents().ageDays(world.getTime());
        Text text = artisan.isPresent() ? Text.translatable(HUD + "cheese_aging_signed", cheese, days, artisan.get(), wheels)
            : Text.translatable(HUD + "cheese_aging", cheese, days, wheels);
        return new HudView(List.of(), List.of(shown), null, -1F, text);
    }

    @Override
    protected void writeData(WriteView view) {
        super.writeData(view);
        KegContents contents = contents();
        if (contents != null) view.put("keg", KegContents.CODEC, contents);
        wood.ifPresent(w -> view.put("wood", Identifier.CODEC, w));
    }

    @Override
    protected void readData(ReadView view) {
        super.readData(view);
        set(view.read("keg", KegContents.CODEC).orElse(null));
        wood = view.read("wood", Identifier.CODEC);
    }

    @Override
    protected void readComponents(ComponentsAccess components) {
        super.readComponents(components);
        KegContents contents = components.get(DataComponentTypesME.KEG_CONTENTS);
        if (contents != null) set(contents);
        wood = Optional.ofNullable(components.get(Dorwinion.KEG_WOOD));
    }

    @Override
    protected void addComponents(ComponentMap.Builder builder) {
        super.addComponents(builder);
        KegContents contents = contents();
        if (contents != null) builder.add(DataComponentTypesME.KEG_CONTENTS, contents);
        wood.ifPresent(w -> builder.add(Dorwinion.KEG_WOOD, w));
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

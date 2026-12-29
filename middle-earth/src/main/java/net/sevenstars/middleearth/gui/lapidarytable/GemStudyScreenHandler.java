package net.sevenstars.middleearth.gui.lapidarytable;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.screen.ArrayPropertyDelegate;
import net.minecraft.screen.PropertyDelegate;
import net.minecraft.screen.ScreenHandlerContext;
import net.minecraft.screen.slot.Slot;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.sevenstars.middleearth.block.registration.DecorativeBlockRegistryME;
import net.sevenstars.middleearth.block.special.lapidarytable.GemStudyBenchBlockEntity;
import net.sevenstars.middleearth.gui.ScreenHandlerRegistryME;
import net.sevenstars.middleearth.item.DataComponentTypesME;
import net.sevenstars.middleearth.item.items.gems.RawGemItem;
import net.sevenstars.middleearth.recipe.lapidary.GemKnowledge;
import net.sevenstars.middleearth.recipe.lapidary.GemStudies;
import net.sevenstars.middleearth.recipe.lapidary.LapidaryEyewear;
import net.sevenstars.middleearth.recipe.lapidary.RefractionReading;
import net.sevenstars.middleearth.recipe.lapidary.StudyBand;
import net.sevenstars.middleearth.recipe.lapidary.StudyGrade;
import net.sevenstars.middleearth.registries.content.gems.GemTypeRegistry;
import net.sevenstars.middleearth.resources.datas.gems.GemType;
import org.jetbrains.annotations.Nullable;

/**
 * Gem Study Bench slots and the server side of the Refraction Reading. Paper and levels are paid on the server when a
 * reading starts; each move and lock is checked against the server's own puzzle, so the client only asks.
 */
public class GemStudyScreenHandler extends LapidaryHandlerBase {
    public static final int START = 0;
    public static final int GEM_LEFT = 1;
    public static final int GEM_RIGHT = 2;
    public static final int GRAB_LAMP = 3;
    public static final int LOCK_RUNE = 10;
    public static final int SET_LAMP = 100;
    public static final int MAX_RUNES = 5;

    public static final int STATE_IDLE = 0;
    public static final int STATE_STUDYING = 1;
    public static final int STATE_DONE = 2;

    private static final int P_STATE = 0;
    private static final int P_LAMP = 1;
    private static final int P_GEM = 2;
    private static final int P_MOVES = 3;
    private static final int P_PAR = 4;
    private static final int P_RUNE_COUNT = 5;
    private static final int P_RUNES = 6;
    private static final int P_LOCKED = P_RUNES + MAX_RUNES;
    private static final int P_GRADE = P_LOCKED + 1;
    private static final int PROPERTY_COUNT = P_GRADE + 1;

    public static final int PAPER_SLOT_X = 170;
    public static final int GEM_SLOT_X = 196;
    public static final int NOTES_SLOT_X = 222;
    private static final int GEM = 0;
    private static final int PAPER = 1;
    private static final int NOTES = 2;
    private static final int PLAYER_SLOTS = 3;

    private final Inventory gemInventory = new SimpleInventory(3) {
        @Override
        public void markDirty() {
            super.markDirty();
            onContentChanged(this);
        }
    };
    private final Inventory paperInventory;
    private final PropertyDelegate properties = new ArrayPropertyDelegate(PROPERTY_COUNT);
    private final @Nullable GemStudyBenchBlockEntity bench;
    private double[][] outline;
    private double index;
    private boolean dragPaid;

    public GemStudyScreenHandler(int syncId, PlayerInventory playerInventory) {
        this(syncId, playerInventory, ScreenHandlerContext.EMPTY, new SimpleInventory(1), null);
    }

    public GemStudyScreenHandler(int syncId, PlayerInventory playerInventory, ScreenHandlerContext context,
                                 GemStudyBenchBlockEntity bench) {
        this(syncId, playerInventory, context, bench.getPaper(), bench);
    }

    private GemStudyScreenHandler(int syncId, PlayerInventory playerInventory, ScreenHandlerContext context,
                                  Inventory paperInventory, @Nullable GemStudyBenchBlockEntity bench) {
        super(ScreenHandlerRegistryME.GEM_STUDY_SCREEN_HANDLER, syncId, playerInventory.player, context, bench,
            bench != null ? bench.users() : null, DecorativeBlockRegistryME.GEM_STUDY_BENCH);
        this.paperInventory = paperInventory;
        this.bench = bench;
        addSlot(new Slot(gemInventory, GEM, GEM_SLOT_X, GEM_SLOT_Y) {
            @Override
            public boolean canInsert(ItemStack stack) {
                return stack.getItem() instanceof RawGemItem && stack.contains(DataComponentTypesME.GEM_TYPE);
            }

            @Override
            public int getMaxItemCount() {
                return 1;
            }

            @Override
            public boolean canTakeItems(PlayerEntity playerEntity) {
                return getState() != STATE_STUDYING;
            }
        });
        addSlot(new Slot(paperInventory, 0, PAPER_SLOT_X, GEM_SLOT_Y) {
            @Override
            public boolean canInsert(ItemStack stack) {
                return stack.isOf(Items.PAPER);
            }
        });
        addSlot(new Slot(gemInventory, NOTES, NOTES_SLOT_X, GEM_SLOT_Y) {
            @Override
            public boolean canInsert(ItemStack stack) {
                return false;
            }
        });
        addPlayerSlots(playerInventory, INVENTORY_X, INVENTORY_Y);
        addProperties(properties);
        takeStudyGem();
    }

    public int getState() {
        return properties.get(P_STATE);
    }

    public int getLamp() {
        return properties.get(P_LAMP);
    }

    public int getGemStep() {
        return properties.get(P_GEM);
    }

    public int getMoves() {
        return properties.get(P_MOVES);
    }

    public int getPar() {
        return properties.get(P_PAR);
    }

    public int getRuneCount() {
        return properties.get(P_RUNE_COUNT);
    }

    public int getRune(int rune) {
        return properties.get(P_RUNES + rune);
    }

    public boolean isLocked(int rune) {
        return (properties.get(P_LOCKED) & (1 << rune)) != 0;
    }

    public @Nullable StudyGrade getLastGrade() {
        int grade = properties.get(P_GRADE);
        return grade > 0 ? StudyGrade.values()[grade - 1] : null;
    }

    public ItemStack getGem() {
        return gemInventory.getStack(GEM);
    }

    public boolean hasPaper() {
        return paperInventory.getStack(0).isOf(Items.PAPER);
    }

    public boolean hasNotesWaiting() {
        return !gemInventory.getStack(NOTES).isEmpty();
    }

    public record Setup(RegistryKey<GemType> gem, StudyBand band, double[][] outline) {
    }

    public static @Nullable Setup setup(ItemStack stack, @Nullable RegistryWrapper.WrapperLookup lookup) {
        RegistryKey<GemType> key = stack.get(DataComponentTypesME.GEM_TYPE);
        if (!(stack.getItem() instanceof RawGemItem) || key == null) {
            return null;
        }
        StudyBand band = StudyBand.of(GemTypeRegistry.get(lookup, key).map(GemType::studyBand).orElse(1));
        return new Setup(key, band, RefractionReading.outline(key.getValue(), band.facets()));
    }

    @Override
    public boolean onButtonClick(PlayerEntity player, int id) {
        if (id == START) {
            return start();
        }
        if (getState() != STATE_STUDYING) {
            return false;
        }
        if (id == GEM_LEFT || id == GEM_RIGHT) {
            properties.set(P_GEM, Math.floorMod(getGemStep() + (id == GEM_RIGHT ? -1 : 1), RefractionReading.STEPS));
            properties.set(P_MOVES, getMoves() + 1);
            dragPaid = false;
            return true;
        }
        if (id == GRAB_LAMP) {
            dragPaid = false;
            return true;
        }
        if (id >= SET_LAMP && id < SET_LAMP + RefractionReading.STEPS) {
            setLamp(id - SET_LAMP);
            return true;
        }
        if (id >= LOCK_RUNE && id < LOCK_RUNE + getRuneCount()) {
            dragPaid = false;
            return lock(id - LOCK_RUNE);
        }
        return false;
    }

    /** One drag of the lamp costs one move, however far it goes. */
    private void setLamp(int lamp) {
        if (lamp != getLamp() && !dragPaid) {
            properties.set(P_MOVES, getMoves() + 1);
            dragPaid = true;
        }
        properties.set(P_LAMP, lamp);
    }

    private boolean start() {
        if (getState() == STATE_STUDYING || isClient()) {
            return false;
        }
        Setup setup = setup(getGem(), player.getEntityWorld().getRegistryManager());
        if (setup == null || hasNotesWaiting()) {
            return false;
        }
        int cost = setup.band().xpLevels();
        if (!hasPaper() || (!player.isCreative() && player.experienceLevel < cost)) {
            return false;
        }
        if (!player.isCreative()) {
            player.addExperienceLevels(-cost);
        }
        paperInventory.removeStack(0, 1);
        paperInventory.markDirty();
        RefractionReading.Puzzle puzzle = RefractionReading.generate(player.getRandom().nextLong(), setup.outline(),
            setup.band().index(), setup.band().runes(), LapidaryEyewear.wornTier(player) > 0);
        outline = setup.outline();
        index = setup.band().index();
        properties.set(P_LAMP, puzzle.startLamp());
        properties.set(P_GEM, puzzle.startGem());
        properties.set(P_MOVES, 0);
        properties.set(P_PAR, puzzle.par());
        properties.set(P_RUNE_COUNT, puzzle.runes().length);
        for (int i = 0; i < MAX_RUNES; i++) {
            properties.set(P_RUNES + i, i < puzzle.runes().length ? puzzle.runes()[i] : 0);
        }
        properties.set(P_LOCKED, 0);
        dragPaid = false;
        properties.set(P_STATE, STATE_STUDYING);
        context.run((world, pos) -> world.playSound(null, pos, SoundEvents.ITEM_BOOK_PAGE_TURN, SoundCategory.BLOCKS,
            1.0F, 1.0F));
        return true;
    }

    private boolean lock(int rune) {
        if (isLocked(rune) || outline == null) {
            return false;
        }
        double exit = RefractionReading.trace(outline, index, getLamp(), getGemStep()).exitDegrees();
        if (!RefractionReading.lights(exit, getRune(rune))) {
            return false;
        }
        properties.set(P_LOCKED, properties.get(P_LOCKED) | (1 << rune));
        int locked = Integer.bitCount(properties.get(P_LOCKED));
        context.run((world, pos) -> world.playSound(null, pos, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME,
            SoundCategory.BLOCKS, 1.0F, 0.8F + 0.15F * locked));
        if (locked == getRuneCount()) {
            finish();
        }
        return true;
    }

    private void finish() {
        StudyGrade grade = StudyGrade.fromMovesOverPar(getMoves() - getPar(), getRuneCount());
        ItemStack gem = getGem();
        RegistryKey<GemType> key = gem.get(DataComponentTypesME.GEM_TYPE);
        gem.set(DataComponentTypesME.STUDY_GRADE, StudyGrade.best(gem.get(DataComponentTypesME.STUDY_GRADE), grade));
        gemInventory.markDirty();
        if (key != null) {
            gemInventory.setStack(NOTES, GemStudies.notes(key, grade));
            if (player instanceof ServerPlayerEntity serverPlayer) {
                GemKnowledge.record(serverPlayer, key, grade);
            }
        }
        properties.set(P_GRADE, grade.ordinal() + 1);
        properties.set(P_STATE, STATE_DONE);
        outline = null;
        context.run((world, pos) -> world.playSound(null, pos, SoundEvents.ENTITY_PLAYER_LEVELUP,
            SoundCategory.BLOCKS, 0.6F, 1.2F));
    }

    @Override
    public void onContentChanged(Inventory inventory) {
        super.onContentChanged(inventory);
        if (inventory != gemInventory) {
            return;
        }
        if (getState() == STATE_DONE && getGem().isEmpty()) {
            properties.set(P_STATE, STATE_IDLE);
            properties.set(P_GRADE, 0);
        }
        if (bench != null && !isClient()) {
            bench.setStudyGem(getGem());
        }
    }

    /** The gem left on the disc comes back into the gem slot when the bench is opened. */
    private void takeStudyGem() {
        if (bench != null && !isClient() && !bench.getStudyGem().isEmpty() && getGem().isEmpty()) {
            gemInventory.setStack(GEM, bench.getStudyGem().copy());
        }
    }

    @Override
    public ItemStack quickMove(PlayerEntity player, int slotIndex) {
        Slot slot = slots.get(slotIndex);
        if (!slot.hasStack() || !slot.canTakeItems(player)) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getStack();
        ItemStack original = stack.copy();
        if (slotIndex < PLAYER_SLOTS) {
            if (!insertItem(stack, PLAYER_SLOTS, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
            slot.onQuickTransfer(stack, original);
        } else if (stack.isOf(Items.PAPER)) {
            if (!insertItem(stack, PAPER, PAPER + 1, false)) {
                return ItemStack.EMPTY;
            }
        } else {
            Slot gemSlot = slots.get(GEM);
            if (gemSlot.hasStack() || !gemSlot.canInsert(stack)) {
                return ItemStack.EMPTY;
            }
            gemSlot.setStack(stack.split(1));
        }
        if (stack.isEmpty()) {
            slot.setStack(ItemStack.EMPTY);
        } else {
            slot.markDirty();
        }
        slot.onTakeItem(player, stack);
        return original;
    }

    /** The gem stays on the disc for the next visit; the notes go to the player. */
    @Override
    public void onClosed(PlayerEntity player) {
        super.onClosed(player);
        ItemStack gem = bench != null && !isClient() ? gemInventory.removeStack(GEM) : ItemStack.EMPTY;
        context.run((world, pos) -> dropInventory(player, gemInventory));
        if (bench != null && !isClient()) {
            bench.setStudyGem(gem);
        }
    }
}

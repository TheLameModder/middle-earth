package net.sevenstars.middleearth.gui.lapidarytable;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.ArrayPropertyDelegate;
import net.minecraft.screen.PropertyDelegate;
import net.minecraft.screen.ScreenHandlerContext;
import net.minecraft.screen.slot.Slot;
import net.sevenstars.middleearth.block.registration.DecorativeBlockRegistryME;
import net.sevenstars.middleearth.block.special.lapidarytable.LapidaryTableBlockEntity;
import net.sevenstars.middleearth.gui.ScreenHandlerRegistryME;
import net.sevenstars.middleearth.item.DataComponentTypesME;
import net.sevenstars.middleearth.item.items.gems.CutGemItem;
import net.sevenstars.middleearth.item.items.gems.GemCut;
import net.sevenstars.middleearth.item.items.gems.RawGemItem;
import net.sevenstars.middleearth.recipe.lapidary.LapidaryTools;
import org.jetbrains.annotations.Nullable;

/**
 * Lapidary Table slots and the server side of the faceting cut. The table checks every step itself (the gem's next
 * cut, the water bucket, the level cost, and how long each facet took), so the client only asks.
 */
public class LapidaryScreenHandler extends LapidaryHandlerBase {
    public static final int FACET_BEGIN = 6;
    public static final int START_CUT = 200;
    public static final int FACET_RESULT = 1000;
    private static final int MAX_SCORE = 100;

    public static final int FACET_WATER_X = 183;
    public static final int FACET_GEM_X = 209;
    public static final int WATER_SLOT = 0;
    private static final int CUT_GEM_SLOT = 1;
    private static final int PLAYER_SLOTS = 2;
    private static final int TIERS_PER_SLOT = 3;

    private final Inventory facetingInventory;
    private final PropertyDelegate facetState;
    private final @Nullable LapidaryTableBlockEntity table;

    public LapidaryScreenHandler(int syncId, PlayerInventory playerInventory) {
        this(syncId, playerInventory, ScreenHandlerContext.EMPTY, new SimpleInventory(2),
            new ArrayPropertyDelegate(LapidaryTableBlockEntity.F_COUNT), null);
    }

    public LapidaryScreenHandler(int syncId, PlayerInventory playerInventory, ScreenHandlerContext context,
                                 LapidaryTableBlockEntity table) {
        this(syncId, playerInventory, context, table.getFaceting(), table.getFacetState(), table);
    }

    private LapidaryScreenHandler(int syncId, PlayerInventory playerInventory, ScreenHandlerContext context,
                                  Inventory facetingInventory, PropertyDelegate facetState,
                                  @Nullable LapidaryTableBlockEntity table) {
        super(ScreenHandlerRegistryME.LAPIDARY_SCREEN_HANDLER, syncId, playerInventory.player, context, table,
            table != null ? table.users() : null, DecorativeBlockRegistryME.LAPIDARY_TABLE);
        this.facetingInventory = facetingInventory;
        this.facetState = facetState;
        this.table = table;
        addSlot(new Slot(facetingInventory, LapidaryTableBlockEntity.WATER, FACET_WATER_X, GEM_SLOT_Y) {
            @Override
            public boolean canInsert(ItemStack stack) {
                return stack.isOf(Items.WATER_BUCKET);
            }

            @Override
            public int getMaxItemCount() {
                return 1;
            }
        });
        addSlot(new Slot(facetingInventory, LapidaryTableBlockEntity.CUT_GEM, FACET_GEM_X, GEM_SLOT_Y) {
            @Override
            public boolean canInsert(ItemStack stack) {
                return isFacetable(stack);
            }

            @Override
            public int getMaxItemCount() {
                return 1;
            }

            @Override
            public boolean canTakeItems(PlayerEntity playerEntity) {
                return !isCutActive();
            }
        });
        addPlayerSlots(playerInventory, INVENTORY_X, INVENTORY_Y);
        addProperties(facetState);
    }

    public static boolean isFacetable(ItemStack stack) {
        return stack.contains(DataComponentTypesME.GEM_TYPE)
            && (stack.getItem() instanceof RawGemItem || stack.getItem() instanceof CutGemItem);
    }

    public ItemStack getCutGem() {
        return facetingInventory.getStack(LapidaryTableBlockEntity.CUT_GEM);
    }

    public int getBenchCap() {
        return facetState.get(LapidaryTableBlockEntity.F_CAP);
    }

    /** The slot's tier number: 0 empty, 1 Masterwork, 2 Relic. */
    public int getUpgradeTier(LapidaryTools.Slot slot) {
        int packed = facetState.get(LapidaryTableBlockEntity.F_UPGRADES);
        for (int i = 0; i < slot.ordinal(); i++) {
            packed /= TIERS_PER_SLOT;
        }
        return packed % TIERS_PER_SLOT;
    }

    public boolean hasWater() {
        return facetingInventory.getStack(LapidaryTableBlockEntity.WATER).isOf(Items.WATER_BUCKET);
    }

    public boolean isCutActive() {
        return facetState.get(LapidaryTableBlockEntity.F_ACTIVE) != 0;
    }

    public GemCut getCut() {
        return GemCut.values()[Math.floorMod(facetState.get(LapidaryTableBlockEntity.F_CUT), GemCut.values().length)];
    }

    public int getFacet() {
        return facetState.get(LapidaryTableBlockEntity.F_FACET);
    }

    public int getScoreSum() {
        return facetState.get(LapidaryTableBlockEntity.F_SUM);
    }

    public boolean isFacetRunning() {
        return facetState.get(LapidaryTableBlockEntity.F_RUNNING) != 0;
    }

    @Override
    public boolean onButtonClick(PlayerEntity player, int id) {
        if (table == null) {
            return false;
        }
        if (id >= START_CUT && id < START_CUT + GemCut.values().length) {
            return table.startCut(GemCut.values()[id - START_CUT], player);
        }
        if (id == FACET_BEGIN) {
            return table.beginFacet(player.getUuid());
        }
        if (id >= FACET_RESULT && id <= FACET_RESULT + MAX_SCORE) {
            return table.facetResult(player.getUuid(), id - FACET_RESULT);
        }
        return false;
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
        } else {
            Slot into = slots.get(stack.isOf(Items.WATER_BUCKET) ? WATER_SLOT : CUT_GEM_SLOT);
            if (into.hasStack() || !into.canInsert(stack)) {
                return ItemStack.EMPTY;
            }
            into.setStack(stack.split(1));
        }
        if (stack.isEmpty()) {
            slot.setStack(ItemStack.EMPTY);
        } else {
            slot.markDirty();
        }
        slot.onTakeItem(player, stack);
        return original;
    }

    /** Leaving mid-facet scores that facet as nothing; the cut itself waits on the table. */
    @Override
    public void onClosed(PlayerEntity player) {
        super.onClosed(player);
        if (table != null) {
            table.abandonFacet(player.getUuid());
        }
    }
}

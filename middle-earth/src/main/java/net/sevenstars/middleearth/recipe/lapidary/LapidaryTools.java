package net.sevenstars.middleearth.recipe.lapidary;

import net.minecraft.item.Item;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.item.ResourceItemsME;
import net.sevenstars.middleearth.recipe.CraftQuality;
import org.jetbrains.annotations.Nullable;

/** Lapidary table upgrade tiers and the quality caps they unlock. */
public enum LapidaryTools {
    MASTERWORK("masterwork", CraftQuality.MASTERWORK),
    RELIC("relic", CraftQuality.RELIC);

    public static final int BARE_CAP = 71;
    public static final int UPGRADE_STEP = 3;
    public static final int MASTERWORK_CAP = 85;
    public static final int RELIC_STEP = 2;
    public static final int RELIC_CAP = 100;

    public enum Slot {
        LENSES, WHEEL, LAMP
    }

    private final String name;
    private final CraftQuality limit;

    LapidaryTools(String name, CraftQuality limit) {
        this.name = name;
        this.limit = limit;
    }

    public String id() {
        return name;
    }

    public CraftQuality limit() {
        return limit;
    }

    public Item upgrade(Slot slot) {
        boolean relic = this == RELIC;
        return switch (slot) {
            case LENSES -> relic ? ResourceItemsME.EXQUISITE_FOCUSING_LENSES : ResourceItemsME.REFINED_FOCUSING_LENSES;
            case WHEEL -> relic ? ResourceItemsME.KHAZAD_GRINDING_WHEEL : ResourceItemsME.ENHANCED_GRINDING_WHEEL;
            case LAMP -> relic ? ResourceItemsME.MIRDAIN_BEAM_LAMP : ResourceItemsME.CITRINE_BULLSEYE_LAMP;
        };
    }

    public static @Nullable LapidaryTools tierOf(Item item) {
        for (LapidaryTools tier : values()) {
            for (Slot slot : Slot.values()) {
                if (tier.upgrade(slot) == item) {
                    return tier;
                }
            }
        }
        return null;
    }

    public static @Nullable Slot slotOf(Item item) {
        for (LapidaryTools tier : values()) {
            for (Slot slot : Slot.values()) {
                if (tier.upgrade(slot) == item) {
                    return slot;
                }
            }
        }
        return null;
    }

    /** The tier every upgrade slot meets, or null while any slot is empty. */
    public static @Nullable LapidaryTools reached(@Nullable LapidaryTools[] upgrades) {
        LapidaryTools reached = RELIC;
        for (LapidaryTools tier : upgrades) {
            if (tier == null) {
                return null;
            }
            if (tier == MASTERWORK) {
                reached = MASTERWORK;
            }
        }
        return reached;
    }

    /**
     * Quality cap: the bare cap plus a step per upgrade fitted; a full set of at least Masterwork starts at the
     * Masterwork cap and adds a step per Relic piece; a full Relic set reaches the Relic cap.
     */
    public static int cap(@Nullable LapidaryTools[] upgrades) {
        LapidaryTools reached = reached(upgrades);
        if (reached == RELIC) {
            return RELIC_CAP;
        }
        int count = 0;
        int relics = 0;
        for (LapidaryTools tier : upgrades) {
            count += tier != null ? 1 : 0;
            relics += tier == RELIC ? 1 : 0;
        }
        return reached == MASTERWORK ? MASTERWORK_CAP + relics * RELIC_STEP : BARE_CAP + count * UPGRADE_STEP;
    }

    public String translationKey() {
        return "lapidary_tools." + MiddleEarth.MOD_ID + "." + name;
    }
}

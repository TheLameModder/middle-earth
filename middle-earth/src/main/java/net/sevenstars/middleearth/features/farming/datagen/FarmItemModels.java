package net.sevenstars.middleearth.features.farming.datagen;

import net.sevenstars.middleearth.datageneration.providers.models.ItemModelKit;
import net.sevenstars.middleearth.features.farming.stake.StakedCrops;

/**
 * Datagen: the item icons of the staked crops, each a flat icon.
 */
public final class FarmItemModels {
    private FarmItemModels() {
    }

    public static void generate(ItemModelKit kit) {
        stakedCrops(kit);
    }

    // The staked crops items, each a flat icon.
    private static void stakedCrops(ItemModelKit kit) {
        kit.flat(StakedCrops.BEAN_SEEDS);
        kit.flat(StakedCrops.COOKED_GREEN_BEANS);
        kit.flat(StakedCrops.GREEN_BEANS);
        kit.flat(StakedCrops.HOP_SEEDS);
        kit.flat(StakedCrops.HOPS);
        kit.flat(StakedCrops.RED_GRAPE_SEEDS);
        kit.flat(StakedCrops.WHITE_GRAPE_SEEDS);
    }
}

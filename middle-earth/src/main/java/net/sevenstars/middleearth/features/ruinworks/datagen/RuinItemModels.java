package net.sevenstars.middleearth.features.ruinworks.datagen;

import net.sevenstars.middleearth.datageneration.providers.models.ItemModelKit;
import net.sevenstars.middleearth.features.ruinworks.RuinWorks;

/**
 * Datagen: the item icons of ruin finds, the pottery shards.
 */
public final class RuinItemModels {
    private RuinItemModels() {
    }

    public static void generate(ItemModelKit kit) {
        ruinWorks(kit);
    }

    // The ruin works items, each a flat icon.
    private static void ruinWorks(ItemModelKit kit) {
        kit.flat(RuinWorks.CARDOLAN_POTTERY_SHARD);
        kit.flat(RuinWorks.DWARVEN_POTTERY_SHARD);
        kit.flat(RuinWorks.EREGION_POTTERY_SHARD);
        kit.flat(RuinWorks.FEANOREAN_POTTERY_SHARD);
    }
}

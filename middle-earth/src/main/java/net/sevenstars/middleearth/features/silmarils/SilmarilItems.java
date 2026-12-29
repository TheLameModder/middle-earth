package net.sevenstars.middleearth.features.silmarils;

import net.minecraft.item.Item;
import net.minecraft.util.Rarity;
import net.sevenstars.middleearth.common.registration.ItemRegistrar;
import net.sevenstars.middleearth.item.utils.ItemGroupsME;

public class SilmarilItems {
    public static final Item SILMARIL_OF_THE_SEA = silmaril("silmaril_of_the_sea");
    public static final Item SILMARIL_OF_THE_EARTH = silmaril("silmaril_of_the_earth");
    public static final Item SILMARIL_OF_THE_SKY = silmaril("silmaril_of_the_sky");

    private static Item silmaril(String name) {
        return ItemRegistrar.register(name, Item::new, new Item.Settings().maxCount(1).rarity(Rarity.EPIC).fireproof(),
                ItemGroupsME.RESOURCES_CONTENTS);
    }
}

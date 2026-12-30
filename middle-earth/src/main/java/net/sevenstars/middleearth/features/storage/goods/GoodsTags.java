package net.sevenstars.middleearth.features.storage.goods;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.sevenstars.middleearth.MiddleEarth;

/** The tags the goods boxes read: what each kind of box takes, which goods lie as items, and the boxes themselves. */
public final class GoodsTags {
    public static final TagKey<Item> BASKET_STORABLE = item("basket_storable");
    public static final TagKey<Item> CRATE_STORABLE = item("crate_storable");
    public static final TagKey<Item> SHOWN_AS_ITEMS = item("shown_as_items");
    public static final TagKey<Block> GOODS_BOXES = TagKey.of(RegistryKeys.BLOCK, MiddleEarth.id("goods_boxes"));

    private GoodsTags() {
    }

    private static TagKey<Item> item(String name) {
        return TagKey.of(RegistryKeys.ITEM, MiddleEarth.id(name));
    }
}

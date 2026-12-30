package net.sevenstars.middleearth.features.storage;

import net.sevenstars.middleearth.common.feature.Feature;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.sevenstars.middleearth.features.storage.goods.StoredGoodsHud;

public class Storage implements Feature {
    @Override
    public void register() {
        Feature.load(StorageBlocks.class, StorageBlockEntities.class);
        StorageScreenHandlers.register();
        Feature.load(StorageItems.class);
        StoredGoodsHud.register();
        // hoppers and pipes fill and empty goods boxes through the same rules as players
        ItemStorage.SIDED.registerForBlockEntity((box, side) -> box.storage(), StorageBlockEntities.GOODS_BOX);
    }
}

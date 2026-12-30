package net.sevenstars.middleearth.features.world.settlement.datagen;

import net.minecraft.data.tag.ProvidedTagBuilder;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;

import java.util.function.Function;

/**
 * The item tags behind a settlement's raw-material needs, for the item tag provider to write: what counts as fuel,
 * stone and timber when a settlement tallies its stores. The shared cobblestone tag is optional, as not every pack
 * has it.
 */
public final class SettlementGoodsTagContent {
    private SettlementGoodsTagContent() {
    }

    /** Fills the settlement goods tags through the item tag provider's builder. */
    public static void items(Function<TagKey<Item>, ProvidedTagBuilder<Item, Item>> tags) {
        tags.apply(own("goods/fuel")).add(Items.COAL, Items.CHARCOAL).addTag(ItemTags.LOGS_THAT_BURN);
        tags.apply(own("goods/stone")).addTag(ItemTags.STONE_CRAFTING_MATERIALS).add(Items.STONE, Items.STONE_BRICKS)
            .addOptionalTag(TagKey.of(RegistryKeys.ITEM, Identifier.of("c", "cobblestones")));
        tags.apply(own("goods/timber")).addTag(ItemTags.LOGS).addTag(ItemTags.PLANKS);
    }

    private static TagKey<Item> own(String path) {
        return TagKey.of(RegistryKeys.ITEM, MiddleEarth.id(path));
    }
}

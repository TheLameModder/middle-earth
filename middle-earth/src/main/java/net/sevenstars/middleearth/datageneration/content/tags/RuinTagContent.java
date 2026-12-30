package net.sevenstars.middleearth.datageneration.content.tags;

import net.minecraft.data.tag.ProvidedTagBuilder;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.TagKey;
import net.sevenstars.middleearth.block.special.remains.RemainsLayout;
import net.sevenstars.middleearth.block.special.statues.Statues;
import net.sevenstars.middleearth.item.EquipmentItemsME;
import net.sevenstars.middleearth.utils.ItemTagsME;

import java.util.function.Function;

/**
 * Item tags for what is found in ruins, for the item tag provider to write: the broken relic weapons and shields, what
 * mends broken relic armour (nothing yet, so the tag is written empty), the extra props laid out with remains, and what
 * may grow on a statue.
 */
public final class RuinTagContent {
    private RuinTagContent() {
    }

    /** Fills the ruin item tags through the item tag provider's builder. */
    public static void items(Function<TagKey<Item>, ProvidedTagBuilder<Item, Item>> tags) {
        tags.apply(ItemTagsME.BROKEN_RELIC_SHIELDS)
            .add(EquipmentItemsME.BROKEN_FEANORIAN_SHIELD, EquipmentItemsME.BROKEN_EREGION_SHIELD);
        tags.apply(ItemTagsME.BROKEN_RELIC_WEAPONS).add(EquipmentItemsME.BROKEN_FEANORIAN_SWORD,
            EquipmentItemsME.BROKEN_FEANORIAN_SPEAR, EquipmentItemsME.BROKEN_EREGION_SWORD,
            EquipmentItemsME.BROKEN_EREGION_SPEAR);
        tags.apply(ItemTagsME.REPAIRS_BROKEN_RELIC_ARMOR);
        tags.apply(RemainsLayout.EXTRA_PROPS).addTag(ItemTagsME.BROKEN_RELIC_WEAPONS)
            .addTag(ItemTagsME.BROKEN_RELIC_SHIELDS);
        tags.apply(Statues.MOSS).add(Items.MOSS_BLOCK, Items.MOSS_CARPET, Items.VINE);
    }
}

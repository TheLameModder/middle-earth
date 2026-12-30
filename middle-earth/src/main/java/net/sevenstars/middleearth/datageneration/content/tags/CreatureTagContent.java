package net.sevenstars.middleearth.datageneration.content.tags;

import net.minecraft.data.tag.ProvidedTagBuilder;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.registry.tag.TagKey;
import net.sevenstars.middleearth.entity.beasts.warg.GaurhothEntity;
import net.sevenstars.middleearth.entity.ghost.HimringGhostEntity;
import net.sevenstars.middleearth.item.DecorativeItemsME;
import net.sevenstars.middleearth.item.ResourceItemsME;
import net.sevenstars.middleearth.item.ToolItemsME;
import net.sevenstars.middleearth.utils.ItemTagsME;

import java.util.function.Function;

import static net.sevenstars.middleearth.item.WeaponItemsME.*;

/**
 * Item tags that creatures react to, for the item tag provider to write: the elven blades that bite a ghost and the
 * lights that keep one off, the silver a werewolf fears (no weapons yet, so that tag is written empty), and the ranged
 * weapons an NPC may carry.
 */
public final class CreatureTagContent {
    private CreatureTagContent() {
    }

    /** Fills the creature item tags through the item tag provider's builder. */
    public static void items(Function<TagKey<Item>, ProvidedTagBuilder<Item, Item>> tags) {
        tags.apply(HimringGhostEntity.BANE).add(ToolItemsME.EDHEL_STEEL_AXE, EDHEL_STEEL_SPEAR, EDHEL_STEEL_SWORD,
            LORIEN_AXE, LORIEN_BOW, LORIEN_DAGGER, LORIEN_GLAIVE, LORIEN_LONGBOW, LORIEN_NOBLE_AXE, LORIEN_NOBLE_DAGGER,
            LORIEN_NOBLE_GLAIVE, LORIEN_NOBLE_LONGBOW, LORIEN_NOBLE_SPEAR, LORIEN_NOBLE_SWORD, LORIEN_SPEAR,
            LORIEN_SWORD, ToolItemsME.MITHRIL_AXE, NOLDORIN_LONGSWORD, WOODLAND_REALM_AXE, WOODLAND_REALM_BOW,
            WOODLAND_REALM_DAGGER, WOODLAND_REALM_LONGBOW, WOODLAND_REALM_LONGSWORD, WOODLAND_REALM_NOBLE_AXE,
            WOODLAND_REALM_NOBLE_BOW, WOODLAND_REALM_NOBLE_DAGGER, WOODLAND_REALM_NOBLE_LONGBOW,
            WOODLAND_REALM_NOBLE_LONGSWORD, WOODLAND_REALM_NOBLE_SPEAR, WOODLAND_REALM_NOBLE_SWORD,
            WOODLAND_REALM_SPEAR, WOODLAND_REALM_SWORD, STING, GLAMDRING, ORCRIST, BARROW_BLADE, NARSIL);
        ProvidedTagBuilder<Item, Item> ward = tags.apply(HimringGhostEntity.WARD)
            .add(Items.TORCH, Items.SOUL_TORCH, Items.COPPER_TORCH, Items.LANTERN, Items.SOUL_LANTERN);
        Items.COPPER_LANTERNS.forEach(ward::add);
        ward.add(DecorativeItemsME.CRUDE_LANTERN, DecorativeItemsME.DWARVEN_LANTERN, DecorativeItemsME.ELVEN_LANTERN,
            DecorativeItemsME.LEAD_LANTERN, DecorativeItemsME.SILVER_LANTERN, DecorativeItemsME.TREATED_STEEL_LANTERN);
        tags.apply(GaurhothEntity.SILVER_WEAPONS);
        tags.apply(GaurhothEntity.SALTING_SILVER).add(ResourceItemsME.SILVER_NUGGET, ResourceItemsME.SILVER_COIN);
        tags.apply(ItemTagsME.NPC_RANGED_WEAPONS).addTag(ItemTags.BOW_ENCHANTABLE)
            .addTag(ItemTags.CROSSBOW_ENCHANTABLE);
    }
}

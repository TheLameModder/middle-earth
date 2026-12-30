package net.sevenstars.middleearth.features.smithing.datagen;

import net.minecraft.data.tag.ProvidedTagBuilder;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.registry.tag.TagKey;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.block.registration.OreStoneSetRegistryME;
import net.sevenstars.middleearth.block.special.refinery.RefineryCrucible;
import net.sevenstars.middleearth.features.building.StoneBlockSetRegistryME;
import net.sevenstars.middleearth.features.cooking.orchard.OrchardItems;
import net.sevenstars.middleearth.features.smithing.SmithingItems;
import net.sevenstars.middleearth.features.smithing.block.OilCauldron;
import net.sevenstars.middleearth.features.smithing.rack.SmithingRacks;
import net.sevenstars.middleearth.item.EquipmentItemsME;
import net.sevenstars.middleearth.item.FoodItemsME;
import net.sevenstars.middleearth.item.ResourceItemsME;
import net.sevenstars.middleearth.item.WeaponItemsME;
import net.sevenstars.middleearth.utils.ItemTagsME;

import java.util.function.Function;

/**
 * The forge's item tags, for the item tag provider to write: the quenching oils, how the smithing racks hold a piece,
 * the refinery's catalysts and fuel, what brass tools and armour are mended with, and zinc in every form it is mined.
 */
public final class SmithingTagContent {
    public static final TagKey<Item> REFINERY_FUEL = own("refinery_fuel");
    public static final TagKey<Item> REPAIRS_BRASS_ARMOR = own("repairs_brass_armor");
    public static final TagKey<Item> ZINC = own("zinc");

    private SmithingTagContent() {
    }

    /** Fills the forge's item tags through the item tag provider's builder. */
    public static void items(Function<TagKey<Item>, ProvidedTagBuilder<Item, Item>> tags) {
        tags.apply(OilCauldron.QUENCH_OILS).add(SmithingItems.OIL_BOTTLE, OrchardItems.OLIVE_OIL);
        tags.apply(SmithingRacks.RACK_BLADE_DOWN).addTag(ItemTags.SWORDS).addTag(own("daggers"))
            .add(EquipmentItemsME.BROKEN_FEANORIAN_SWORD, EquipmentItemsME.BROKEN_EREGION_SWORD);
        tags.apply(SmithingRacks.RACK_HEAD_UP).add(WeaponItemsME.LORIEN_GLAIVE, WeaponItemsME.LORIEN_NOBLE_GLAIVE);
        tags.apply(RefineryCrucible.CATALYST).add(ResourceItemsME.CITRINE_SHARD, ResourceItemsME.SWAN_FEATHER,
            ResourceItemsME.RED_AGATE_SHARD, FoodItemsME.TOUGH_BERRIES, ResourceItemsME.QUARTZ_SHARD, Items.CHARCOAL,
            StoneBlockSetRegistryME.CALCITE_SET.baseBlocks.rocks().asItem(), Items.FERMENTED_SPIDER_EYE,
            StoneBlockSetRegistryME.LIMESTONE_SET.baseBlocks.rocks().asItem(), Items.BONE_MEAL,
            ResourceItemsME.DIRTY_BONE, ResourceItemsME.STARLIGHT_PHIAL, ResourceItemsME.ASH, FoodItemsME.BIRCH_WATER);
        tags.apply(REFINERY_FUEL).add(Items.COAL, Items.CHARCOAL, Items.COAL_BLOCK);
        tags.apply(ItemTagsME.BRASS_TOOL_MATERIALS).add(ResourceItemsME.BRASS_INGOT);
        tags.apply(REPAIRS_BRASS_ARMOR).add(ResourceItemsME.BRASS_INGOT);
        tags.apply(ZINC).add(ResourceItemsME.ZINC_INGOT, ResourceItemsME.RAW_ZINC,
            OreStoneSetRegistryME.STONE.zinc_ore().asItem(), OreStoneSetRegistryME.DEEPSLATE.zinc_ore().asItem(),
            OreStoneSetRegistryME.ASHEN.zinc_ore().asItem(), OreStoneSetRegistryME.KHAGALABAN.zinc_ore().asItem(),
            OreStoneSetRegistryME.CALCITE.zinc_ore().asItem(), OreStoneSetRegistryME.LIMESTONE.zinc_ore().asItem(),
            OreStoneSetRegistryME.NURGON.zinc_ore().asItem());
    }

    private static TagKey<Item> own(String path) {
        return TagKey.of(RegistryKeys.ITEM, MiddleEarth.id(path));
    }
}

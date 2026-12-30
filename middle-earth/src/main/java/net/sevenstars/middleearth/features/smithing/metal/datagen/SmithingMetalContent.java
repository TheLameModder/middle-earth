package net.sevenstars.middleearth.features.smithing.metal.datagen;

import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.item.equipment.trim.ArmorTrimMaterial;
import net.minecraft.item.equipment.trim.ArmorTrimMaterials;
import net.minecraft.registry.Registerable;
import net.minecraft.registry.RegistryKey;

import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.smithing.metal.SmithingMetal;
import net.sevenstars.middleearth.item.ResourceItemsME;
import net.sevenstars.middleearth.item.utils.SmithingTrimMaterialsME;
import net.sevenstars.middleearth.registries.DynamicRegistriesME;

import java.util.Optional;

/**
 * Datagen: the smithing metals, each with the trim its stock and parts carry, its ingot and nugget, and its raw
 * ore item where it is mined. A soft metal can be worked cold on the anvil; a hard one must be heated first.
 */
public final class SmithingMetalContent {
    // whether the anvil takes the metal cold or only once heated
    private enum Working { COLD, HOT }

    private SmithingMetalContent() {
    }

    public static void bootstrap(Registerable<SmithingMetal> context) {
        soft(context, "brass", SmithingTrimMaterialsME.BRASS, ResourceItemsME.BRASS_INGOT,
            ResourceItemsME.BRASS_NUGGET);
        hard(context, "bronze", SmithingTrimMaterialsME.BRONZE, ResourceItemsME.BRONZE_INGOT,
            ResourceItemsME.BRONZE_NUGGET);
        hard(context, "burzum_steel", SmithingTrimMaterialsME.BURZUM_STEEL, ResourceItemsME.BURZUM_STEEL_INGOT,
            ResourceItemsME.BURZUM_STEEL_NUGGET);
        soft(context, "copper", ArmorTrimMaterials.COPPER, Items.COPPER_INGOT, Items.COPPER_NUGGET, Items.RAW_COPPER);
        hard(context, "crude", SmithingTrimMaterialsME.CRUDE, ResourceItemsME.CRUDE_INGOT,
            ResourceItemsME.CRUDE_NUGGET);
        hard(context, "edhel_steel", SmithingTrimMaterialsME.EDHEL_STEEL, ResourceItemsME.EDHEL_STEEL_INGOT,
            ResourceItemsME.EDHEL_STEEL_NUGGET);
        soft(context, "gold", ArmorTrimMaterials.GOLD, Items.GOLD_INGOT, Items.GOLD_NUGGET, Items.RAW_GOLD);
        hard(context, "iron", ArmorTrimMaterials.IRON, Items.IRON_INGOT, Items.IRON_NUGGET, Items.RAW_IRON);
        hard(context, "khazad_steel", SmithingTrimMaterialsME.KHAZAD_STEEL, ResourceItemsME.KHAZAD_STEEL_INGOT,
            ResourceItemsME.KHAZAD_STEEL_NUGGET);
        soft(context, "lead", SmithingTrimMaterialsME.LEAD, ResourceItemsME.LEAD_INGOT, ResourceItemsME.LEAD_NUGGET,
            ResourceItemsME.RAW_LEAD);
        soft(context, "mithril", SmithingTrimMaterialsME.MITHRIL, ResourceItemsME.MITHRIL_INGOT,
            ResourceItemsME.MITHRIL_NUGGET, ResourceItemsME.RAW_MITHRIL);
        soft(context, "silver", SmithingTrimMaterialsME.SILVER, ResourceItemsME.SILVER_INGOT,
            ResourceItemsME.SILVER_NUGGET, ResourceItemsME.RAW_SILVER);
        hard(context, "steel", SmithingTrimMaterialsME.STEEL, ResourceItemsME.STEEL_INGOT,
            ResourceItemsME.STEEL_NUGGET);
        hard(context, "thikil_mahalul", SmithingTrimMaterialsME.THIKIL_MAHALUL, ResourceItemsME.THIKIL_MAHALUL_INGOT,
            ResourceItemsME.THIKIL_MAHALUL_NUGGET);
        soft(context, "tin", SmithingTrimMaterialsME.TIN, ResourceItemsME.TIN_INGOT, ResourceItemsME.TIN_NUGGET,
            ResourceItemsME.RAW_TIN);
        hard(context, "zinc", SmithingTrimMaterialsME.ZINC, ResourceItemsME.ZINC_INGOT, ResourceItemsME.ZINC_NUGGET,
            ResourceItemsME.RAW_ZINC);
    }

    private static void soft(Registerable<SmithingMetal> context, String name, RegistryKey<ArmorTrimMaterial> trim,
                             Item ingot, Item nugget) {
        register(context, name, trim, ingot, nugget, Optional.empty(), Working.COLD);
    }

    private static void soft(Registerable<SmithingMetal> context, String name, RegistryKey<ArmorTrimMaterial> trim,
                             Item ingot, Item nugget, Item raw) {
        register(context, name, trim, ingot, nugget, Optional.of(raw), Working.COLD);
    }

    private static void hard(Registerable<SmithingMetal> context, String name, RegistryKey<ArmorTrimMaterial> trim,
                             Item ingot, Item nugget) {
        register(context, name, trim, ingot, nugget, Optional.empty(), Working.HOT);
    }

    private static void hard(Registerable<SmithingMetal> context, String name, RegistryKey<ArmorTrimMaterial> trim,
                             Item ingot, Item nugget, Item raw) {
        register(context, name, trim, ingot, nugget, Optional.of(raw), Working.HOT);
    }

    private static void register(Registerable<SmithingMetal> context, String name, RegistryKey<ArmorTrimMaterial> trim,
                                 Item ingot, Item nugget, Optional<Item> raw, Working working) {
        context.register(RegistryKey.of(DynamicRegistriesME.SMITHING_METAL, MiddleEarth.id(name)),
            new SmithingMetal(trim.getValue(), ingot, Optional.of(nugget), raw, working == Working.COLD));
    }
}

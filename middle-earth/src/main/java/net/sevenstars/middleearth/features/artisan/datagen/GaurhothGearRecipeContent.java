package net.sevenstars.middleearth.features.artisan.datagen;

import net.minecraft.data.recipe.RecipeGenerator;
import net.minecraft.item.Item;
import net.minecraft.recipe.book.RecipeCategory;

import net.sevenstars.middleearth.datageneration.providers.recipes.RecipeKit;
import net.sevenstars.middleearth.item.EquipmentItemsME;
import net.sevenstars.middleearth.resources.datas.common.DispositionType;

import static net.minecraft.item.Items.LEATHER;
import static net.minecraft.item.Items.STRING;
import static net.sevenstars.middleearth.item.EquipmentItemsME.GAURHOTH_PELT;

/**
 * Datagen: the artisan-table recipes for gear made from a gaurhoth pelt: the pelt cloak and hood, worked onto a plain
 * cloak or hood, and the pelt jerkin, leggings and boots, sewn with leather. The ingredients are listed in the
 * table's slot order. Open to any disposition.
 */
public final class GaurhothGearRecipeContent {
    // the experience a sewn pelt piece gives, as the other second-tier armour does; attachments give none
    private static final int ARMOR_XP = 1;
    private static final int ATTACHMENT_XP = 0;

    private GaurhothGearRecipeContent() {
    }

    public static void generate(RecipeKit kit) {
        gear(kit, EquipmentItemsME.GAURHOTH_CLOAK, "back_attachment", ATTACHMENT_XP,
            STRING, GAURHOTH_PELT, STRING, STRING, EquipmentItemsME.CLOAK, STRING);
        gear(kit, EquipmentItemsME.GAURHOTH_HOOD, "helmet_attachment", ATTACHMENT_XP,
            GAURHOTH_PELT, EquipmentItemsME.HOOD, GAURHOTH_PELT, GAURHOTH_PELT, STRING, GAURHOTH_PELT);
        gear(kit, EquipmentItemsME.GAURHOTH_PELT_BOOTS, "boots", ARMOR_XP,
            GAURHOTH_PELT, GAURHOTH_PELT, LEATHER, LEATHER);
        gear(kit, EquipmentItemsME.GAURHOTH_PELT_JERKIN, "chestplate", ARMOR_XP,
            GAURHOTH_PELT, LEATHER, GAURHOTH_PELT, LEATHER, GAURHOTH_PELT, LEATHER, GAURHOTH_PELT, LEATHER);
        gear(kit, EquipmentItemsME.GAURHOTH_PELT_LEGGINGS, "leggings", ARMOR_XP,
            GAURHOTH_PELT, LEATHER, GAURHOTH_PELT, LEATHER, GAURHOTH_PELT, LEATHER, LEATHER);
    }

    // "<gear>_artisan" under the given tab, unlocked by holding a gaurhoth pelt
    private static void gear(RecipeKit kit, Item gear, String tab, int xp, Item... slots) {
        ArtisanTableRecipeJsonBuilder builder = ArtisanTableRecipeJsonBuilder.createArtisanRecipe(kit.items(),
            RecipeCategory.COMBAT, gear.getDefaultStack(), tab, DispositionType.NEUTRAL, xp);
        for (Item slot : slots) builder.input(slot);
        kit.offer(RecipeGenerator.getItemPath(gear) + "_artisan", builder, GAURHOTH_PELT);
    }
}

package net.sevenstars.middleearth.features.smithing.datagen;

import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.recipe.book.CookingRecipeCategory;
import net.minecraft.recipe.book.RecipeCategory;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;

import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.datageneration.providers.recipes.RecipeKit;
import net.sevenstars.middleearth.features.smithing.SmithingItems;
import net.sevenstars.middleearth.item.ResourceItemsME;
import net.sevenstars.middleearth.item.ToolItemsME;

/**
 * Datagen: the smith's crafting recipes: brass mail and scale parts, smithing hammer and tongs, and zinc smelting.
 */
public final class SmithingRecipeContent {
    // the zinc ores of every stone, as the item tags gather them
    private static final TagKey<Item> ZINC_ORES = TagKey.of(RegistryKeys.ITEM, MiddleEarth.id("zinc_ores"));

    private SmithingRecipeContent() {
    }

    public static void generate(RecipeKit kit) {
        parts(kit);
        tools(kit);
    }

    // Brass mail and scales, the parts a smith makes armour of.
    private static void parts(RecipeKit kit) {
        kit.shaped("brass_mail_rings", RecipeCategory.MISC, kit.partStack(ResourceItemsME.MAIL_RING, 4, "brass"))
                .pattern(" N ", "N N", " N ")
                .key('N', ResourceItemsME.BRASS_NUGGET)
                .offer();
        kit.shaped("brass_mail", RecipeCategory.MISC, kit.partStack(ResourceItemsME.MAIL, 1, "brass"))
                .pattern(" N ", "NNN", " N ")
                .key('N', kit.part(ResourceItemsME.MAIL_RING, "brass"), ResourceItemsME.MAIL_RING)
                .offer();
        kit.shaped("brass_scales", RecipeCategory.MISC, kit.partStack(ResourceItemsME.SCALE, 5, "brass"))
                .pattern("NNN", "NNN", " N ")
                .key('N', ResourceItemsME.BRASS_NUGGET)
                .offer();
        kit.shaped("brass_scale_mail", RecipeCategory.MISC, kit.partStack(ResourceItemsME.SCALE_MAIL, 2, "brass"))
                .pattern("SMS", "MSM", "SMS")
                .key('M', kit.part(ResourceItemsME.MAIL_RING, "brass"), ResourceItemsME.MAIL_RING)
                .key('S', kit.part(ResourceItemsME.SCALE, "brass"), ResourceItemsME.SCALE)
                .offer();
    }

    // The smith's hammer and tongs, and zinc smelted from its ore.
    private static void tools(RecipeKit kit) {
        kit.shaped("brass_smithing_hammer", RecipeCategory.MISC, SmithingItems.BRASS_SMITHING_HAMMER, 1)
                .pattern("MSM", " S ")
                .key('M', ResourceItemsME.BRASS_INGOT)
                .key('S', Items.STICK)
                .offer();
        kit.shaped("copper_smithing_tongs", RecipeCategory.TOOLS, ToolItemsME.COPPER_SMITHING_TONGS, 1)
                .pattern(" CC", "SCC", " S ")
                .key('C', Items.COPPER_INGOT)
                .key('S', Items.STICK)
                .offer();
        kit.shaped("steel_smithing_tongs", RecipeCategory.TOOLS, ToolItemsME.STEEL_SMITHING_TONGS, 1)
                .pattern(" SS", "RSS", " R ")
                .key('S', ResourceItemsME.STEEL_INGOT)
                .key('R', kit.part(ResourceItemsME.ROD, "steel"), ResourceItemsME.ROD)
                .offer();
        kit.shaped("crucible_tongs", RecipeCategory.TOOLS, SmithingItems.CRUCIBLE_TONGS, 1)
                .pattern(" SS", "RNS", " R ")
                .key('S', kit.part(ResourceItemsME.ROD, "steel"), ResourceItemsME.ROD)
                .key('R', kit.part(ResourceItemsME.LARGE_ROD, "steel"), ResourceItemsME.LARGE_ROD)
                .key('N', ResourceItemsME.BRONZE_NUGGET)
                .offer();
        kit.cooking("zinc_ingot_from_smelting_raw_zinc", RecipeKit.Cooker.SMELTING, CookingRecipeCategory.MISC,
                RecipeCategory.MISC, ResourceItemsME.RAW_ZINC, ResourceItemsME.ZINC_INGOT, 0.7F, 200);
        kit.cooking("zinc_ingot_from_smelting_zinc_ore", RecipeKit.Cooker.SMELTING, CookingRecipeCategory.MISC,
                RecipeCategory.MISC, ZINC_ORES, ResourceItemsME.ZINC_INGOT, 0.7F, 200);
    }
}

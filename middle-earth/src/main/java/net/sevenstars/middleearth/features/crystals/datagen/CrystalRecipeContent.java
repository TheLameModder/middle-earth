package net.sevenstars.middleearth.features.crystals.datagen;

import net.minecraft.recipe.book.CraftingRecipeCategory;
import net.minecraft.recipe.book.RecipeCategory;

import net.sevenstars.middleearth.block.registration.BlockRegistryME;
import net.sevenstars.middleearth.block.registration.DecorativeBlockRegistryME;
import net.sevenstars.middleearth.datageneration.providers.recipes.RecipeKit;
import net.sevenstars.middleearth.features.building.StoneBlockSetRegistryME;
import net.sevenstars.middleearth.features.crystals.LuminousBlocks;
import net.sevenstars.middleearth.item.ResourceItemsME;
import net.sevenstars.middleearth.recipe.RingLoreTomeBindingRecipe;
import net.sevenstars.middleearth.recipe.lapidary.EyewearLensesRecipe;
import net.sevenstars.middleearth.recipe.lapidary.GemStudiesBookRecipe;

/**
 * Datagen: the recipes of gems and luminous crystals: gem blocks, crystal lights and the gem-lore special recipes.
 */
public final class CrystalRecipeContent {
    private CrystalRecipeContent() {
    }

    public static void generate(RecipeKit kit) {
        gemBlocks(kit);
        luminous(kit);
    }

    // Blocks of raw gems.
    private static void gemBlocks(RecipeKit kit) {
        kit.shaped("beryl_block", RecipeCategory.BUILDING_BLOCKS, BlockRegistryME.BERYL_BLOCK.asItem(), 1)
                .pattern("RRR", "RRR", "RRR")
                .key('R', ResourceItemsME.RAW_BERYL)
                .offer();
        kit.shaped("hadorite_block", RecipeCategory.BUILDING_BLOCKS, BlockRegistryME.HADORITE_BLOCK.asItem(), 1)
                .pattern("RRR", "RRR", "RRR")
                .key('R', ResourceItemsME.RAW_HADORITE)
                .offer();
        kit.shaped("moonstone_block", RecipeCategory.BUILDING_BLOCKS, BlockRegistryME.MOONSTONE_BLOCK.asItem(), 1)
                .pattern("RRR", "RRR", "RRR")
                .key('R', ResourceItemsME.RAW_MOONSTONE)
                .offer();
        kit.shaped("onyx_block", RecipeCategory.BUILDING_BLOCKS, BlockRegistryME.ONYX_BLOCK.asItem(), 1)
                .pattern("RRR", "RRR", "RRR")
                .key('R', ResourceItemsME.RAW_ONYX)
                .offer();
        kit.shaped("opal_block", RecipeCategory.BUILDING_BLOCKS, BlockRegistryME.OPAL_BLOCK.asItem(), 1)
                .pattern("RRR", "RRR", "RRR")
                .key('R', ResourceItemsME.RAW_OPAL)
                .offer();
    }

    // Luminous crystal blocks and what they light, and the special recipes of gem lore.
    private static void luminous(RecipeKit kit) {
        kit.shaped("crystal_mirror", RecipeCategory.BUILDING_BLOCKS,
                DecorativeBlockRegistryME.CRYSTAL_MIRROR.asItem(), 1)
                .pattern("BSB", "BCB", "N N")
                .key('B', ResourceItemsME.BRONZE_INGOT)
                .key('S', LuminousBlocks.LUMINOUS_SHARD)
                .key('C', LuminousBlocks.LUMINOUS_CRYSTAL_BLOCK.asItem())
                .key('N', ResourceItemsME.BRONZE_NUGGET)
                .offer();
        kit.shaped("light_concentrator", RecipeCategory.BUILDING_BLOCKS,
                DecorativeBlockRegistryME.LIGHT_CONCENTRATOR.asItem(), 1)
                .pattern("BSB", "ZCZ", "BZB")
                .key('B', ResourceItemsME.BRONZE_INGOT)
                .key('S', LuminousBlocks.LUMINOUS_SHARD)
                .key('C', LuminousBlocks.LUMINOUS_CRYSTAL_BLOCK.asItem())
                .key('Z', StoneBlockSetRegistryME.IZHERABAN_SET.polishedBlocks.base())
                .offer();
        kit.shaped("luminous_crystal_block", RecipeCategory.BUILDING_BLOCKS,
                LuminousBlocks.LUMINOUS_CRYSTAL_BLOCK.asItem(), 1)
                .pattern("SS", "SS")
                .key('S', LuminousBlocks.LUMINOUS_SHARD)
                .offer();
        kit.shaped("crystal_brazier", RecipeCategory.BUILDING_BLOCKS, LuminousBlocks.CRYSTAL_BRAZIER.asItem(), 1)
                .pattern(" S ", " C ", "BBB")
                .key('B', ResourceItemsME.BRONZE_INGOT)
                .key('S', LuminousBlocks.LUMINOUS_SHARD)
                .key('C', LuminousBlocks.LUMINOUS_CRYSTAL_BLOCK.asItem())
                .offer();
        kit.special("eyewear_lenses", new EyewearLensesRecipe(CraftingRecipeCategory.EQUIPMENT));
        kit.special("gem_studies_book", new GemStudiesBookRecipe(CraftingRecipeCategory.MISC));
        kit.special("ring_lore_tome_binding", new RingLoreTomeBindingRecipe(CraftingRecipeCategory.MISC));
    }
}

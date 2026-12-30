package net.sevenstars.middleearth.features.ruinworks.datagen;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.BlockStateComponent;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.recipe.book.CraftingRecipeCategory;
import net.minecraft.recipe.book.RecipeCategory;

import net.sevenstars.middleearth.block.registration.DecorativeBlockRegistryME;
import net.sevenstars.middleearth.block.special.pots.MendedPotBlock;
import net.sevenstars.middleearth.datageneration.providers.recipes.RecipeKit;
import net.sevenstars.middleearth.features.ruinworks.MendVesselRecipe;
import net.sevenstars.middleearth.features.ruinworks.RuinWorks;
import net.sevenstars.middleearth.item.ResourceItemsME;

/**
 * Datagen: the recipes for ruin-work: vases from shards, mosaics from tiles, and mending a broken vessel.
 */
public final class RuinRecipeContent {
    private RuinRecipeContent() {
    }

    public static void generate(RecipeKit kit) {
        ruins(kit);
    }

    // Vases and mosaics put back together from what ruins leave, and the special mending recipe.
    private static void ruins(RecipeKit kit) {
        kit.shapeless("dwarven_vase", RecipeCategory.BUILDING_BLOCKS, DecorativeBlockRegistryME.DWARVEN_VASE.asItem(),
                1)
                .input(Items.CLAY, Items.GOLD_NUGGET)
                .offer();
        kit.shaped("dwarven_vase_from_shards", RecipeCategory.BUILDING_BLOCKS,
                mended(DecorativeBlockRegistryME.DWARVEN_VASE.asItem()))
                .pattern("###", "# #", "###")
                .key('#', RuinWorks.DWARVEN_POTTERY_SHARD)
                .offer();
        kit.shaped("noldorin_vase_from_shards", RecipeCategory.BUILDING_BLOCKS,
                mended(DecorativeBlockRegistryME.NOLDORIN_VASE.asItem()))
                .pattern("###", "# #", "###")
                .key('#', ResourceItemsME.NOLDORIN_POTTERY_SHARD)
                .offer();
        kit.shaped("noldorin_mosaic_from_tiles", RecipeCategory.BUILDING_BLOCKS,
                DecorativeBlockRegistryME.NOLDORIN_MOSAIC.asItem(), 1)
                .pattern("##", "##")
                .key('#', ResourceItemsME.NOLDORIN_MOSAIC_TILE)
                .offer();
        kit.special("mend_vessel", new MendVesselRecipe(CraftingRecipeCategory.MISC));
    }

    // a vase put back together, placed as mended
    private static ItemStack mended(Item vase) {
        ItemStack stack = new ItemStack(vase);
        stack.set(DataComponentTypes.BLOCK_STATE, BlockStateComponent.DEFAULT.with(MendedPotBlock.MENDED, true));
        return stack;
    }
}

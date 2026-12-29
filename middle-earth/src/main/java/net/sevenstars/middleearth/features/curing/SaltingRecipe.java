package net.sevenstars.middleearth.features.curing;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.RecipeSerializer;
import net.minecraft.recipe.SpecialCraftingRecipe;
import net.minecraft.recipe.book.CraftingRecipeCategory;
import net.minecraft.recipe.input.CraftingRecipeInput;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.world.World;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.meals.MealShare;

/**
 * Salting in the crafting grid: one salt (white or pink) and up to four pieces of the same raw meat or fish that the
 * drying rack cures give back that many pieces, salted.
 */
public class SaltingRecipe extends SpecialCraftingRecipe {
    public static final TagKey<Item> SALT = TagKey.of(RegistryKeys.ITEM, MiddleEarth.id("salt"));
    public static final int MAX_PIECES = 4;
    public static final RecipeSerializer<SaltingRecipe> SERIALIZER = new SpecialRecipeSerializer<>(SaltingRecipe::new);

    public SaltingRecipe(CraftingRecipeCategory category) {
        super(category);
    }

    @Override
    public boolean matches(CraftingRecipeInput grid, World world) {
        ItemStack piece = firstPiece(grid);
        return pieces(grid) > 0 && !MealShare.partEaten(piece) && Cure.of(world, piece.getItem()) != null;
    }

    @Override
    public ItemStack craft(CraftingRecipeInput grid, RegistryWrapper.WrapperLookup lookup) {
        int pieces = pieces(grid);
        return pieces > 0 ? Salting.salted(firstPiece(grid), pieces) : ItemStack.EMPTY;
    }

    /** How many pieces one salt and the rest of the grid salt: 0 unless it is exactly one salt and 1-4 matching unsalted pieces. */
    static int pieces(CraftingRecipeInput grid) {
        int salt = 0, pieces = 0;
        ItemStack first = ItemStack.EMPTY;
        for (int i = 0; i < grid.size(); i++) {
            ItemStack stack = grid.getStackInSlot(i);
            if (stack.isEmpty()) continue;
            if (stack.isIn(SALT)) {
                salt++;
            } else if (Salting.isSalted(stack) || !first.isEmpty() && !ItemStack.areItemsAndComponentsEqual(first, stack)) {
                return 0;
            } else {
                if (first.isEmpty()) first = stack;
                pieces++;
            }
        }
        return salt == 1 && pieces <= MAX_PIECES ? pieces : 0;
    }

    private static ItemStack firstPiece(CraftingRecipeInput grid) {
        for (int i = 0; i < grid.size(); i++) {
            ItemStack stack = grid.getStackInSlot(i);
            if (!stack.isEmpty() && !stack.isIn(SALT)) return stack;
        }
        return ItemStack.EMPTY;
    }

    @Override
    public RecipeSerializer<SaltingRecipe> getSerializer() {
        return SERIALIZER;
    }
}

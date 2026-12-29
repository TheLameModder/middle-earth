package net.sevenstars.middleearth.features.artisan;

import java.util.List;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.RecipeEntry;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.World;
import net.sevenstars.middleearth.common.recipe.MultipleStackRecipeInput;
import net.sevenstars.middleearth.features.artisan.recipe.ArtisanRecipe;
import net.sevenstars.middleearth.item.DataComponentTypesME;
import net.sevenstars.middleearth.item.dataComponents.ArtisanDataComponent;
import net.sevenstars.middleearth.recipe.RecipesME;
import net.sevenstars.middleearth.resources.datas.common.DispositionType;
import org.jetbrains.annotations.Nullable;

/**
 * Crafting at an Artisan Table, the one path for every artisan: the table's screen and settlement crafters both come
 * here. The inputs (the table's enabled slots, in order) match the recipes of one category; a recipe with a disposition
 * other than neutral is open only to that disposition, and one naming no known disposition only to a creative player.
 * The crafted piece carries its maker and lasts a quarter longer than the plain item, as it always has at the table.
 */
public final class ArtisanCrafting {
    private static final float DURABILITY_BONUS = 0.25F;

    private ArtisanCrafting() {}

    /** The recipes the inputs make in {@code category} for an artisan of {@code disposition}; null opens every one. */
    public static List<RecipeEntry<ArtisanRecipe>> matches(ServerWorld world, List<ItemStack> inputs, String category,
                                                           @Nullable DispositionType disposition) {
        if (inputs.isEmpty()) return List.of();
        return world.getRecipeManager().getAllMatches(RecipesME.ARTISAN_TABLE_SUPPLIER.get(), new MultipleStackRecipeInput(inputs), world)
            .filter(entry -> entry.value().category.equals(category) && opens(entry.value().disposition, disposition))
            .toList();
    }

    /** Whether a recipe of {@code needed} disposition (as its data names it) is open to an artisan; null opens every one. */
    public static boolean opens(String needed, @Nullable DispositionType artisan) {
        DispositionType recipe = DispositionType.parse(needed);
        if (artisan == null) return true;
        return recipe == DispositionType.NEUTRAL || recipe != null && recipe == artisan;
    }

    /** The disposition a player's stored name stands for; neutral when it is empty or unknown (none chosen yet). */
    public static DispositionType ofArtisan(@Nullable String name) {
        DispositionType parsed = DispositionType.parse(name);
        return parsed == null ? DispositionType.NEUTRAL : parsed;
    }

    /** The piece a recipe makes from the inputs, stamped with its maker; the inputs themselves are the caller's to use up. */
    public static ItemStack craft(World world, RecipeEntry<ArtisanRecipe> recipe, List<ItemStack> inputs, ArtisanDataComponent maker) {
        ItemStack piece = recipe.value().craft(new MultipleStackRecipeInput(inputs), world.getRegistryManager());
        piece.set(DataComponentTypesME.ARTISAN_DATA, maker);
        if (piece.get(DataComponentTypes.MAX_DAMAGE) != null) {
            piece.set(DataComponentTypes.MAX_DAMAGE, (int) (piece.getMaxDamage() * (1 + DURABILITY_BONUS)));
        }
        return piece;
    }
}

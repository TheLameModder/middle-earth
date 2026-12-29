package net.sevenstars.middleearth.mixin.meals;

import net.minecraft.recipe.ShapelessRecipe;
import net.minecraft.recipe.input.CraftingRecipeInput;
import net.minecraft.world.World;
import net.sevenstars.middleearth.features.meals.MealShare;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Shapeless crafting matches by item alone, never through Ingredient.test, so it refuses part-eaten dishes here. */
@Mixin(ShapelessRecipe.class)
public abstract class PartEatenShapelessMixin {
    @Inject(method = "matches(Lnet/minecraft/recipe/input/CraftingRecipeInput;Lnet/minecraft/world/World;)Z", at = @At("HEAD"), cancellable = true)
    private void middleearth$partEaten(CraftingRecipeInput input, World world, CallbackInfoReturnable<Boolean> cir) {
        for (int slot = 0; slot < input.size(); slot++) {
            if (MealShare.partEaten(input.getStackInSlot(slot))) {
                cir.setReturnValue(false);
                return;
            }
        }
    }
}

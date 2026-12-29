package net.sevenstars.middleearth.mixin.meals;

import net.minecraft.item.ItemStack;
import net.minecraft.recipe.Ingredient;
import net.sevenstars.middleearth.features.meals.MealShare;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A part-eaten dish from a laid meal fits no ingredient: shaped crafting, furnaces and every station that tests ingredients. */
@Mixin(Ingredient.class)
public abstract class PartEatenIngredientMixin {
    @Inject(method = "test(Lnet/minecraft/item/ItemStack;)Z", at = @At("HEAD"), cancellable = true)
    private void middleearth$partEaten(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (MealShare.partEaten(stack)) cir.setReturnValue(false);
    }
}

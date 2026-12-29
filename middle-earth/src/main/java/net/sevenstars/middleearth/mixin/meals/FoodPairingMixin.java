package net.sevenstars.middleearth.mixin.meals;

import net.minecraft.component.type.ConsumableComponent;
import net.minecraft.component.type.FoodComponent;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.sevenstars.middleearth.features.meals.Pairings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Anything eaten, from the hand or from a table, is checked against the drink-and-dish pairings. */
@Mixin(FoodComponent.class)
public abstract class FoodPairingMixin {
    @Inject(method = "onConsume", at = @At("TAIL"))
    private void middleearth$pairing(World world, LivingEntity user, ItemStack stack, ConsumableComponent consumable, CallbackInfo ci) {
        if (!world.isClient()) Pairings.ate(user, stack);
    }
}

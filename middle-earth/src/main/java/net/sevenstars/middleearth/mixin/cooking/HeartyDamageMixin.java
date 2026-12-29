package net.sevenstars.middleearth.mixin.cooking;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.sevenstars.middleearth.features.drinks.HeartyEffect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Hearty takes its share in the step where vanilla applies Resistance, after armour
@Mixin(LivingEntity.class)
public abstract class HeartyDamageMixin {
    @Inject(method = "modifyAppliedDamage", at = @At("RETURN"), cancellable = true)
    private void middleearth$hearty(DamageSource source, float amount, CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(HeartyEffect.reduce((LivingEntity) (Object) this, source, cir.getReturnValueF()));
    }
}

package net.sevenstars.middleearth.mixin.cooking;

import net.minecraft.entity.player.PlayerEntity;
import net.sevenstars.middleearth.common.food.HungerDrain;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Hunger-slowing effects (Waybread, Well Fed): each takes its share of the exhaustion the player gains. */
@Mixin(PlayerEntity.class)
public abstract class WaybreadExhaustionMixin {
    @ModifyVariable(method = "addExhaustion", at = @At("HEAD"), argsOnly = true)
    private float middleearth$hungerDrain(float exhaustion) {
        return HungerDrain.scale((PlayerEntity) (Object) this, exhaustion);
    }
}

package net.sevenstars.middleearth.mixin.cooking;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.entity.player.HungerManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.sevenstars.middleearth.common.food.HungerDrain;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Hunger-slowing effects also cut what healing from a full belly costs (this exhaustion bypasses PlayerEntity.addExhaustion). */
@Mixin(HungerManager.class)
public abstract class WaybreadRegenMixin {
    @ModifyArg(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/player/HungerManager;addExhaustion(F)V"))
    private float middleearth$hungerDrainRegen(float exhaustion, @Local(argsOnly = true) ServerPlayerEntity player) {
        return HungerDrain.scale(player, exhaustion);
    }
}

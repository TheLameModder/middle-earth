package net.sevenstars.middleearth.mixin.wildlife;

import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.entity.Entity;
import net.sevenstars.middleearth.features.wildlife.animals.StoutsnoutRide;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Gives a Stoutsnout's rider this frame's seat in their render state, whatever renderer draws them. */
@Mixin(EntityRenderer.class)
public abstract class StoutsnoutRiderStateMixin {
    @Inject(method = "getAndUpdateRenderState(Lnet/minecraft/entity/Entity;F)Lnet/minecraft/client/render/entity/state/EntityRenderState;", at = @At("RETURN"))
    private void middleEarth$stoutsnoutRide(Entity entity, float tickProgress, CallbackInfoReturnable<EntityRenderState> cir) {
        StoutsnoutRide.capture(entity, cir.getReturnValue(), tickProgress);
    }
}

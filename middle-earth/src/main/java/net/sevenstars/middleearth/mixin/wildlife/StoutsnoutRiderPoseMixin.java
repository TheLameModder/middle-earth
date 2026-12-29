package net.sevenstars.middleearth.mixin.wildlife;

import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import net.sevenstars.middleearth.features.wildlife.animals.StoutsnoutRide;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Spreads a Stoutsnout rider's legs down the flanks and leans them with the gait, after vanilla's riding pose. */
@Mixin(BipedEntityModel.class)
public abstract class StoutsnoutRiderPoseMixin {
    @Inject(method = "setAngles(Lnet/minecraft/client/render/entity/state/BipedEntityRenderState;)V", at = @At("TAIL"))
    private void middleEarth$straddle(BipedEntityRenderState state, CallbackInfo ci) {
        StoutsnoutRide.pose((BipedEntityModel<?>) (Object) this, state);
    }
}

package net.sevenstars.middleearth.mixin.wildlife;

import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.sevenstars.middleearth.features.wildlife.animals.StoutsnoutRide;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Adds a Stoutsnout's gait to a first-person rider's view bob; vanilla only bobs the view with View Bobbing on. */
@Mixin(GameRenderer.class)
public abstract class StoutsnoutRiderCameraMixin {
    @Inject(method = "bobView(Lnet/minecraft/client/util/math/MatrixStack;F)V", at = @At("TAIL"))
    private void middleEarth$stoutsnoutBob(MatrixStack matrices, float tickProgress, CallbackInfo ci) {
        StoutsnoutRide.bobCamera(matrices, tickProgress);
    }
}

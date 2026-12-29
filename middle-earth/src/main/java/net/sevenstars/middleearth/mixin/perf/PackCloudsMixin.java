package net.sevenstars.middleearth.mixin.perf;

import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import net.sevenstars.middleearth.client.clouds.PackClouds;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Our clouds and lightning while a shader pack draws the world: after the world render returns, when the pack's own
// passes are done and our drawing is no longer painted over. require = 0: a shader mod that redirects this call
// removes the target, and that must never stop the game loading; the clouds and lightning then stay off under that pack
@Mixin(GameRenderer.class)
public abstract class PackCloudsMixin {
    @Inject(method = "renderWorld", require = 0, at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/render/WorldRenderer;render(Lnet/minecraft/client/util/memory/ObjectAllocator;Lnet/minecraft/client/render/RenderTickCounter;ZLnet/minecraft/client/render/Camera;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lorg/joml/Vector4f;Z)V"))
    private void middleearth$packClouds(RenderTickCounter tickCounter, CallbackInfo ci) {
        PackClouds.afterWorld(tickCounter.getTickProgress(false));
    }
}
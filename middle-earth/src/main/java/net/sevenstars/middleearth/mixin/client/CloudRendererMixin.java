package net.sevenstars.middleearth.mixin.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.CloudRenderMode;
import net.minecraft.client.render.CloudRenderer;
import net.minecraft.util.math.Vec3d;
import net.sevenstars.middleearth.client.clouds.CaveCloudFade;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// vanilla's flat cloud plane fades out underground in Middle-earth (see CaveCloudFade)
@Environment(EnvType.CLIENT)
@Mixin(CloudRenderer.class)
public class CloudRendererMixin {
    @ModifyVariable(method = "renderClouds", at = @At("HEAD"), argsOnly = true, index = 1)
    private int fadeClouds(int color, int unused, CloudRenderMode mode, float cloudHeight, Vec3d cameraPos, long time, float tickProgress) {
        return CaveCloudFade.fade(MinecraftClient.getInstance().world, color, cameraPos, time, tickProgress);
    }

    @Inject(method = "renderClouds", at = @At("HEAD"), cancellable = true)
    private void skipHiddenClouds(int color, CloudRenderMode mode, float cloudHeight, Vec3d cameraPos, long time, float tickProgress, CallbackInfo ci) {
        if (CaveCloudFade.gone()) ci.cancel();
    }
}

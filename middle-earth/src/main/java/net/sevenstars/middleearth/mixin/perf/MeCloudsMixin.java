package net.sevenstars.middleearth.mixin.perf;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.CloudRenderMode;
import net.minecraft.client.render.CloudRenderer;
import net.minecraft.util.math.Vec3d;
import net.sevenstars.middleearth.client.clouds.MeCloudRenderer;
import net.sevenstars.middleearth.client.settings.PassTimer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Middle-earth draws its own clouds; other dimensions, and the vanilla visuals setting, keep vanilla's
@Mixin(CloudRenderer.class)
public abstract class MeCloudsMixin {
    @Inject(method = "renderClouds", at = @At("HEAD"), cancellable = true)
    private void middleearth$meClouds(int color, CloudRenderMode mode, float cloudHeight, Vec3d cameraPos, long time, float tickProgress, CallbackInfo ci) {
        if (!MeCloudRenderer.drawsIn(MinecraftClient.getInstance().world)) return;
        PassTimer.begin("me clouds");
        boolean drawn;
        try {
            drawn = MeCloudRenderer.render(mode, cameraPos, time, tickProgress);
        } finally {
            PassTimer.end("me clouds");
        }
        if (drawn) ci.cancel();
    }
}

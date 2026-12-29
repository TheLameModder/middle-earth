package net.sevenstars.middleearth.mixin.client;

import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.fog.FogData;
import net.minecraft.client.render.fog.WaterFogModifier;
import net.minecraft.client.world.ClientWorld;
import net.sevenstars.middleearth.features.water.client.WaterLook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// once vanilla has worked out the water's visibility, the water look flags its own underwater fog (WaterLook)
@Mixin(WaterFogModifier.class)
public abstract class WaterFogMixin {
    @Inject(method = "applyStartEndModifier", at = @At("TAIL"), require = 1)
    private void middleEarth$underwaterFog(FogData data, Camera camera, ClientWorld world, float viewDistance, RenderTickCounter tickCounter, CallbackInfo ci) {
        WaterLook.underwaterFog(data);
    }
}

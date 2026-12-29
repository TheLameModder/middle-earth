package net.sevenstars.middleearth.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gl.GpuSampler;
import net.minecraft.client.render.BlockRenderLayerGroup;
import net.minecraft.client.render.SectionRenderState;
import net.minecraft.client.render.WorldRenderer;
import net.sevenstars.middleearth.client.settings.PassTimer;
import net.sevenstars.middleearth.features.water.client.WaterLook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// the water look's per-frame values are worked out as the translucent terrain (water) starts to draw, and its GPU time
// gets its own pass timer span
@Mixin(WorldRenderer.class)
public abstract class WaterTranslucentMixin {
    @WrapOperation(method = "*", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/SectionRenderState;renderSection(Lnet/minecraft/client/render/BlockRenderLayerGroup;Lnet/minecraft/client/gl/GpuSampler;)V"))
    private void middleEarth$waterFrame(SectionRenderState state, BlockRenderLayerGroup group, GpuSampler sampler, Operation<Void> original) {
        if (group != BlockRenderLayerGroup.TRANSLUCENT) {
            original.call(state, group, sampler);
            return;
        }
        WaterLook.beginTranslucent();
        PassTimer.begin("translucent");
        try {
            original.call(state, group, sampler);
        } finally {
            PassTimer.end("translucent");
            WaterLook.endTranslucent();
        }
    }
}

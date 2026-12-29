package net.sevenstars.middleearth.mixin.client;

import net.minecraft.client.gl.GlCommandEncoder;
import net.minecraft.client.gl.RenderPassImpl;
import net.sevenstars.middleearth.features.water.client.WaterLook;
import net.sevenstars.middleearth.mixin.perf.RenderPassPipelineAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collection;

// once a pass has bound its program, the water look hands a translucent terrain pass, or the far view, its values (WaterLook)
@Mixin(GlCommandEncoder.class)
public abstract class WaterUniformsMixin {
    @Inject(method = "setupRenderPass", at = @At("RETURN"), require = 1)
    private void middleEarth$waterUniforms(RenderPassImpl pass, Collection<String> skipped, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ()) return;
        if (WaterLook.drawingWater()) WaterLook.apply(((RenderPassPipelineAccessor) pass).middleearth$pipeline().program());
        else if (WaterLook.drawingFar()) WaterLook.applyFar(((RenderPassPipelineAccessor) pass).middleearth$pipeline().program());
    }
}

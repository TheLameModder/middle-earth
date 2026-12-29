package net.sevenstars.middleearth.mixin.perf;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.gl.ShaderProgram;
import net.sevenstars.middleearth.client.render.BrickSamplerUnits;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

// hands every freshly linked program to BrickSamplerUnits, which gives its light brick samplers their own texture units
@Mixin(ShaderProgram.class)
public abstract class BrickSamplerUnitsMixin {
    @Inject(method = "set", at = @At("TAIL"))
    private void middleearth$brickUnits(List<RenderPipeline.UniformDescription> uniforms, List<String> samplers, CallbackInfo ci) {
        BrickSamplerUnits.bind(((ShaderProgram) (Object) this).getGlRef());
    }
}

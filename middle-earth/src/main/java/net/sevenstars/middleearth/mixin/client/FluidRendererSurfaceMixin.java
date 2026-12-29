package net.sevenstars.middleearth.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.block.FluidRenderer;
import net.minecraft.fluid.FluidState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockRenderView;
import net.sevenstars.middleearth.features.water.client.WaterMeshStats;
import net.sevenstars.middleearth.features.water.client.WaterMeshing;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Water vertices carry a description of their water (flow, sea, frost) in place of vanilla's fixed up normal, for the
// terrain shader's water look; see WaterMeshing and WaterSurfaceCode
@Mixin(FluidRenderer.class)
public abstract class FluidRendererSurfaceMixin {
    @Inject(method = "render", at = @At("HEAD"), require = 1)
    private void middleEarth$surfaceStart(BlockRenderView world, BlockPos pos, VertexConsumer consumer, BlockState block, FluidState fluid, CallbackInfo ci) {
        WaterMeshStats.fluidStart();
        WaterMeshing.begin(world, pos, fluid);
    }

    @Inject(method = "render", at = @At("RETURN"), require = 1)
    private void middleEarth$surfaceEnd(BlockRenderView world, BlockPos pos, VertexConsumer consumer, BlockState block, FluidState fluid, CallbackInfo ci) {
        WaterMeshing.end();
        WaterMeshStats.fluidEnd();
    }

    @WrapOperation(method = "vertex", require = 1, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/VertexConsumer;normal(FFF)Lnet/minecraft/client/render/VertexConsumer;"))
    private VertexConsumer middleEarth$surface(VertexConsumer consumer, float nx, float ny, float nz, Operation<VertexConsumer> original,
                                               @Local(argsOnly = true, ordinal = 0) float x, @Local(argsOnly = true, ordinal = 2) float z) {
        int code = WaterMeshing.vertexCode(x, z);
        if (code == WaterMeshing.NONE) return original.call(consumer, nx, ny, nz);
        return original.call(consumer, WaterMeshing.normalX(code), WaterMeshing.normalY(code), WaterMeshing.normalZ(code));
    }
}

package net.sevenstars.middleearth.mixin.climate.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.block.FluidRenderer;
import net.minecraft.fluid.FluidState;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockRenderView;
import net.sevenstars.middleearth.features.water.RiverFlow;
import net.sevenstars.middleearth.features.water.client.WaterFrost;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Frost rim: surface water touching a bank or ice turns pale as the air nears that water's freezing limit (WaterFrost).
// A vertex tint set when the chunk is meshed, so it costs nothing per frame
@Mixin(FluidRenderer.class)
public abstract class FluidRendererFrostMixin {
    private static final ThreadLocal<float[]> middleEarth$frost = ThreadLocal.withInitial(() -> new float[1]);

    @Inject(method = "render", at = @At("HEAD"))
    private void middleEarth$frostStart(BlockRenderView world, BlockPos pos, VertexConsumer consumer, BlockState block, FluidState fluid, CallbackInfo ci) {
        middleEarth$frost.get()[0] = RiverFlow.clientInMiddleEarth && fluid.isIn(FluidTags.WATER) ? WaterFrost.rim(world, pos, fluid) : 0;
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void middleEarth$frostEnd(BlockRenderView world, BlockPos pos, VertexConsumer consumer, BlockState block, FluidState fluid, CallbackInfo ci) {
        middleEarth$frost.get()[0] = 0;
        WaterFrost.release();
    }

    @WrapOperation(method = "vertex", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/VertexConsumer;color(FFFF)Lnet/minecraft/client/render/VertexConsumer;"))
    private VertexConsumer middleEarth$frostTint(VertexConsumer consumer, float r, float g, float b, float a, Operation<VertexConsumer> original) {
        float f = middleEarth$frost.get()[0];
        if (f > 0) {
            r += (WaterFrost.TINT[0] - r) * f;
            g += (WaterFrost.TINT[1] - g) * f;
            b += (WaterFrost.TINT[2] - b) * f;
        }
        return original.call(consumer, r, g, b, a);
    }
}

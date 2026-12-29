package net.sevenstars.middleearth.mixin.perf;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.render.BlockRenderLayer;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.chunk.Buffers;
import net.minecraft.client.render.chunk.ChunkBuilder;
import net.sevenstars.middleearth.client.render.SectionDraws;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Batched terrain draws: region-relative opaque meshes go to SectionDraws instead of vanilla's per-section draw list,
// which then neither makes a draw nor writes a uniform for them. A value modifier rather than a wrap, so the
// per-section, per-layer call allocates nothing. SectionDraws.take applies the Hi-Z test itself, so the order this
// runs in beside HiZSectionMixin doesn't matter
@Mixin(WorldRenderer.class)
public abstract class SectionBatchListMixin {
    @Inject(method = "renderBlockLayers", at = @At("HEAD"), require = 1)
    private void middleearth$beginBatch(Matrix4fc matrix, double cameraX, double cameraY, double cameraZ, CallbackInfoReturnable<?> cir) {
        SectionDraws.beginFrame(matrix, cameraX, cameraY, cameraZ);
    }

    // the loop's layer is the only BlockRenderLayer local live at this call (the earlier loop's slot holds an int)
    @ModifyExpressionValue(method = "renderBlockLayers", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/chunk/AbstractChunkRenderData;getBuffersForLayer(Lnet/minecraft/client/render/BlockRenderLayer;)Lnet/minecraft/client/render/chunk/Buffers;"))
    private Buffers middleearth$batchOpaque(Buffers buffers, @Local ChunkBuilder.BuiltChunk chunk, @Local BlockRenderLayer layer) {
        return SectionDraws.take(chunk, layer, buffers) ? null : buffers;
    }
}

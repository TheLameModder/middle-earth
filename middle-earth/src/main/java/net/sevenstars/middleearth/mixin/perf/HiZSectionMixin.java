package net.sevenstars.middleearth.mixin.perf;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.chunk.Buffers;
import net.minecraft.client.render.chunk.ChunkBuilder;
import net.sevenstars.middleearth.client.render.HiZ;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// Hi-Z occlusion: a section hidden behind terrain is left out of every layer's draw list, batched or not. A value
// modifier rather than a wrap, so the per-section, per-layer call allocates nothing
@Mixin(WorldRenderer.class)
public abstract class HiZSectionMixin {
    @ModifyExpressionValue(method = "renderBlockLayers", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/chunk/AbstractChunkRenderData;getBuffersForLayer(Lnet/minecraft/client/render/BlockRenderLayer;)Lnet/minecraft/client/render/chunk/Buffers;"))
    private Buffers middleearth$hiZ(Buffers buffers, @Local ChunkBuilder.BuiltChunk chunk) {
        if (buffers == null || HiZ.sectionVisible(chunk.getOrigin())) return buffers;
        return null;
    }
}

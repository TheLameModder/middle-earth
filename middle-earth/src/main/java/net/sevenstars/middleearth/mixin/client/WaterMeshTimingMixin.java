package net.sevenstars.middleearth.mixin.client;

import com.mojang.blaze3d.systems.VertexSorter;
import net.minecraft.client.render.chunk.BlockBufferAllocatorStorage;
import net.minecraft.client.render.chunk.ChunkRendererRegion;
import net.minecraft.client.render.chunk.SectionBuilder;
import net.minecraft.util.math.ChunkSectionPos;
import net.sevenstars.middleearth.features.water.client.WaterMeshStats;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Times each section build for WaterMeshStats (only while GPU Timings is on)
@Mixin(SectionBuilder.class)
public abstract class WaterMeshTimingMixin {
    @Inject(method = "build", at = @At("HEAD"), require = 1)
    private void middleearth$timeBuildStart(ChunkSectionPos sectionPos, ChunkRendererRegion region, VertexSorter sorter,
                                           BlockBufferAllocatorStorage allocators, CallbackInfoReturnable<SectionBuilder.RenderData> cir) {
        WaterMeshStats.buildStart();
    }

    @Inject(method = "build", at = @At("RETURN"), require = 1)
    private void middleearth$timeBuildEnd(ChunkSectionPos sectionPos, ChunkRendererRegion region, VertexSorter sorter,
                                         BlockBufferAllocatorStorage allocators, CallbackInfoReturnable<SectionBuilder.RenderData> cir) {
        WaterMeshStats.buildEnd();
    }
}

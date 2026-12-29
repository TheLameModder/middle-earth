package net.sevenstars.middleearth.mixin.perf;

import net.minecraft.server.world.ChunkHolder;
import net.minecraft.server.world.ServerChunkLoadingManager;
import net.sevenstars.middleearth.perf.ServerCounters;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Counts unloading chunks by the status they reached (see ServerCounters). */
@Mixin(ServerChunkLoadingManager.class)
public abstract class UnloadStatusCountMixin {
    @Inject(method = "tryUnloadChunk", at = @At("HEAD"), require = 1)
    private void middleearth$countUnload(long pos, ChunkHolder holder, CallbackInfo ci) {
        ServerCounters.unloaded(holder.getLatestStatus());
    }
}

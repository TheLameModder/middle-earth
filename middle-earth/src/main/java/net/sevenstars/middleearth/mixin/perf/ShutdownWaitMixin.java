package net.sevenstars.middleearth.mixin.perf;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.server.world.ChunkHolder;
import net.minecraft.server.world.ChunkTaskScheduler;
import net.minecraft.server.world.ServerChunkLoadingManager;
import net.minecraft.server.world.ServerLightingProvider;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.poi.PointOfInterestStorage;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.perf.GenTraffic;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.Queue;

/**
 * On stop the server waits until every world reports nothing left to unload, save or light. If that wait runs past
 * 30 s, this logs every 30 s which of those conditions still holds, with the generation lanes' state, so a stop that
 * never finishes says why. Only reads; server thread.
 */
@Mixin(ServerChunkLoadingManager.class)
public abstract class ShutdownWaitMixin {
    @Unique private static final long MIDDLEEARTH$FIRST_REPORT_NS = 30_000_000_000L, MIDDLEEARTH$REPORT_EVERY_NS = 30_000_000_000L;

    @Shadow @Final ServerWorld world;
    @Shadow @Final private ServerLightingProvider lightingProvider;
    @Shadow @Final private Long2ObjectLinkedOpenHashMap<ChunkHolder> chunksToUnload;
    @Shadow @Final private Long2ObjectLinkedOpenHashMap<ChunkHolder> currentChunkHolders;
    @Shadow @Final private PointOfInterestStorage pointOfInterestStorage;
    @Shadow @Final LongSet unloadedChunks;
    @Shadow @Final private Queue<Runnable> unloadTaskQueue;
    @Shadow @Final private ChunkTaskScheduler worldGenScheduler;
    @Shadow @Final private ChunkTaskScheduler lightScheduler;
    @Shadow public abstract net.minecraft.server.world.ChunkLevelManager getLevelManager();

    @Unique private long middleearth$waitSince, middleearth$nextReport;

    @Inject(method = "shouldDelayShutdown", at = @At("RETURN"), require = 0)
    private void middleearth$reportLongWait(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ()) {
            middleearth$waitSince = 0;
            return;
        }
        long now = System.nanoTime();
        if (middleearth$waitSince == 0) {
            middleearth$waitSince = now;
            middleearth$nextReport = now + MIDDLEEARTH$FIRST_REPORT_NS;
            return;
        }
        if (now < middleearth$nextReport) return;
        middleearth$nextReport = now + MIDDLEEARTH$REPORT_EVERY_NS;
        List<String> holding = new ArrayList<>();
        if (lightingProvider.hasUpdates()) holding.add("light updates");
        if (!chunksToUnload.isEmpty()) holding.add(chunksToUnload.size() + " chunks to unload");
        if (!currentChunkHolders.isEmpty()) holding.add(currentChunkHolders.size() + " chunk holders");
        if (pointOfInterestStorage.hasUnsavedElements()) holding.add("unsaved points of interest");
        if (!unloadedChunks.isEmpty()) holding.add(unloadedChunks.size() + " unloaded chunks");
        if (!unloadTaskQueue.isEmpty()) holding.add(unloadTaskQueue.size() + " unload tasks");
        if (worldGenScheduler.shouldDelayShutdown()) holding.add("generation tasks");
        if (lightScheduler.shouldDelayShutdown()) holding.add("light tasks");
        if (getLevelManager().shouldDelayShutdown()) holding.add("ticket level updates");
        MiddleEarth.LOGGER.logWarn("Stopping " + world.getRegistryKey().getValue() + " has waited "
                + (now - middleearth$waitSince) / 1_000_000_000L + " s on: " + String.join(", ", holding)
                + " (world generation: " + GenTraffic.describeAll() + ")");
    }
}

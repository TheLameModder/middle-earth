package net.sevenstars.middleearth.mixin.perf;

import net.minecraft.server.world.ChunkHolder;
import net.minecraft.server.world.ServerChunkLoadingManager;
import net.minecraft.world.poi.PointOfInterestStorage;
import net.sevenstars.middleearth.perf.PoiRetention;
import net.sevenstars.middleearth.perf.PoiRetentionHolder;
import net.sevenstars.middleearth.perf.RegionStorageMemory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BooleanSupplier;

/** Hands chunk unloads and the end of each tick to PoiRetention, which lets old points-of-interest sections go. */
@Mixin(ServerChunkLoadingManager.class)
public abstract class PoiRetentionMixin implements PoiRetentionHolder {
    @Shadow @Final private PointOfInterestStorage pointOfInterestStorage;
    @Unique private final PoiRetention middleearth$poiRetention = new PoiRetention();

    @Inject(method = "tryUnloadChunk", at = @At("HEAD"), require = 1)
    private void middleearth$unloading(long pos, ChunkHolder holder, CallbackInfo ci) {
        middleearth$poiRetention.unloading(pos);
    }

    @Inject(method = "tick(Ljava/util/function/BooleanSupplier;)V", at = @At("TAIL"), require = 1)
    private void middleearth$forgetOld(BooleanSupplier shouldKeepTicking, CallbackInfo ci) {
        middleearth$poiRetention.tick((ServerChunkLoadingManager) (Object) this, pointOfInterestStorage);
    }

    @Override
    public PoiRetention middleearth$poiRetention() {
        return middleearth$poiRetention;
    }

    @Override
    public int middleearth$poiSections() {
        return ((RegionStorageMemory) pointOfInterestStorage).middleearth$loadedSections();
    }
}

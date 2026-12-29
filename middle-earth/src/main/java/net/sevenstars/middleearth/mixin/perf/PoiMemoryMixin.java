package net.sevenstars.middleearth.mixin.perf;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.world.HeightLimitView;
import net.minecraft.world.poi.PointOfInterestSet;
import net.minecraft.world.storage.SerializingRegionBasedStorage;
import net.sevenstars.middleearth.perf.RegionStorageMemory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.Optional;

/**
 * Vanilla keeps one entry per section for every chunk whose points of interest were ever read, and never removes any:
 * on a big world with many explorers the map passed 12 million entries (a 384 MB table at 8 GB). A chunk whose sections
 * are saved, not loading and hold no point of interest can leave memory; a later lookup loads it back from disk exactly
 * as it does for a chunk never seen. See PoiRetention for which chunks are let go and when.
 */
@Mixin(SerializingRegionBasedStorage.class)
public abstract class PoiMemoryMixin implements RegionStorageMemory {
    @Shadow @Final private Long2ObjectMap<Optional<?>> loadedElements;
    @Shadow @Final private LongLinkedOpenHashSet unsavedElements;
    @Shadow @Final private LongSet loadedChunks;
    @Shadow @Final private Long2ObjectMap<?> pendingLoads;
    @Shadow @Final private Object lock;
    @Shadow @Final protected HeightLimitView world;

    // from the server thread, which alone writes loadedElements; loadedChunks and pendingLoads are shared with worker
    // threads under lock, so the whole check-and-remove holds it and a load racing in either starts afresh or waits
    @Override
    public Forget middleearth$forget(long chunk) {
        synchronized (lock) {
            if (!loadedChunks.contains(chunk)) return Forget.NOT_LOADED;
            if (unsavedElements.contains(chunk)) return Forget.UNSAVED;
            if (pendingLoads.containsKey(chunk)) return Forget.LOADING;
            int x = ChunkPos.getPackedX(chunk), z = ChunkPos.getPackedZ(chunk);
            int bottom = world.getBottomSectionCoord(), sections = world.countVerticalSections();
            for (int y = bottom; y < bottom + sections; y++) {
                Optional<?> held = loadedElements.get(ChunkSectionPos.asLong(x, y, z));
                if (held != null && held.isPresent() && !isEmpty(held.get())) return Forget.IN_USE;
            }
            for (int y = bottom; y < bottom + sections; y++) loadedElements.remove(ChunkSectionPos.asLong(x, y, z));
            loadedChunks.remove(chunk);
            return Forget.FORGOTTEN;
        }
    }

    @Override
    public int middleearth$loadedSections() {
        return loadedElements.size();
    }

    // anything that isn't a point-of-interest set is never treated as empty, so it is kept
    @org.spongepowered.asm.mixin.Unique
    private static boolean isEmpty(Object section) {
        return section instanceof PointOfInterestSet set && ((PointOfInterestSetAccessor) set).middleearth$points().isEmpty();
    }
}

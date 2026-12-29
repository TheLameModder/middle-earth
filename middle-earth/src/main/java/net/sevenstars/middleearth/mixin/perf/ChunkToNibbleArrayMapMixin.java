package net.sevenstars.middleearth.mixin.perf;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.world.chunk.ChunkNibbleArray;
import net.minecraft.world.chunk.ChunkToNibbleArrayMap;
import net.sevenstars.middleearth.perf.LayeredLightMap;
import net.sevenstars.middleearth.perf.LightLayers;
import net.sevenstars.middleearth.perf.LightSnapshotSource;
import net.sevenstars.middleearth.perf.LightStats;
import net.sevenstars.middleearth.perf.ShardedNibbleMap;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Records which light sections the light thread changed, so each published snapshot only carries those
 * (see LayeredLightMap). All changes to a light map go through put, removeChunk and replaceWithCopy, and only
 * the light thread makes them and publishes, so no locking is needed. A sharded map (ShardedNibbleMap) publishes per
 * region; a flat one, or one that flattened, publishes as one layered map.
 */
@Mixin(ChunkToNibbleArrayMap.class)
public abstract class ChunkToNibbleArrayMapMixin implements LightSnapshotSource {
    @Shadow
    public abstract void clearCache();

    // rebuild the full copy once the changes reach 1/32 of the map, so a publish never costs more than that
    @Unique private static final int MIN_CHANGES_BEFORE_REBUILD = 1024;
    // publishes kept as separate layers before they are folded into one; a lookup checks at most this many small maps
    @Unique private static final int MAX_LAYERS = 4;

    @Unique private final LongOpenHashSet middleearth$changed = new LongOpenHashSet();
    @Unique private LayeredLightMap middleearth$published;
    // the live map the flat chain was built from: a chain from another map (the one sharding replaced) is never layered on
    @Unique private Object middleearth$publishedFrom;

    @Inject(method = "put", at = @At("TAIL"))
    private void middleearth$trackPut(long pos, ChunkNibbleArray data, CallbackInfo ci) {
        middleearth$changed.add(pos);
    }

    @Inject(method = "removeChunk", at = @At("TAIL"))
    private void middleearth$trackRemove(long pos, CallbackInfoReturnable<ChunkNibbleArray> cir) {
        middleearth$changed.add(pos);
    }

    @Inject(method = "replaceWithCopy", at = @At("TAIL"))
    private void middleearth$trackReplace(long pos, CallbackInfoReturnable<ChunkNibbleArray> cir) {
        middleearth$changed.add(pos);
    }

    @Override
    public Long2ObjectOpenHashMap<ChunkNibbleArray> middleearth$snapshot(Long2ObjectOpenHashMap<ChunkNibbleArray> live) {
        // sections changed since the last publish are frozen from here on (the next write copies them), so they can
        // be swapped for their compact form; the lookup cache may still hold the old arrays
        if (LightLayers.ENABLED) {
            boolean swapped = false;
            for (LongIterator it = middleearth$changed.iterator(); it.hasNext(); ) {
                long pos = it.nextLong();
                ChunkNibbleArray array = live.get(pos);
                if (array == null) continue;
                ChunkNibbleArray compact = LightLayers.compact(array);
                if (compact != array) {
                    live.put(pos, compact);
                    swapped = true;
                }
            }
            if (swapped) clearCache();
        }
        if (live instanceof ShardedNibbleMap sharded && !sharded.isFlat()) {
            Long2ObjectOpenHashMap<ChunkNibbleArray> next = sharded.publish(middleearth$changed);
            middleearth$changed.clear();
            return next;
        }
        return middleearth$flatSnapshot(live);
    }

    @Unique
    private Long2ObjectOpenHashMap<ChunkNibbleArray> middleearth$flatSnapshot(Long2ObjectOpenHashMap<ChunkNibbleArray> live) {
        LayeredLightMap last = middleearth$publishedFrom == live ? middleearth$published : null;
        int limit = Math.max(MIN_CHANGES_BEFORE_REBUILD, live.size() >> 5);
        LayeredLightMap next;
        if (last == null || last.totalChanges + middleearth$changed.size() > limit) {
            next = new LayeredLightMap(live.clone(), new Long2ObjectOpenHashMap<>(), null);
        } else if (last.depth >= MAX_LAYERS) {
            // a long chain slows every lookup: fold it into one layer (one copy every few publishes, not every publish)
            Long2ObjectOpenHashMap<ChunkNibbleArray> merged = last.mergedChanges();
            putChanged(live, merged);
            next = new LayeredLightMap(last.base, merged, null);
        } else {
            Long2ObjectOpenHashMap<ChunkNibbleArray> changes = new Long2ObjectOpenHashMap<>(middleearth$changed.size());
            putChanged(live, changes);
            next = new LayeredLightMap(last.base, changes, last);
        }
        if (LightStats.ON) middleearth$countPublish(last, next);
        middleearth$changed.clear();
        middleearth$published = next;
        middleearth$publishedFrom = live;
        return next;
    }

    // a full rebuild copies the whole map either way; otherwise layers copy what this publish (or a fold) holds, where
    // one merged change map would have copied every change since the rebuild
    @Unique
    private void middleearth$countPublish(LayeredLightMap last, LayeredLightMap next) {
        boolean rebuilt = last == null || next.base != last.base;
        int copied = rebuilt ? next.base.size() : next.changes.size();
        int merged = rebuilt ? next.base.size() : last.totalChanges + middleearth$changed.size();
        LightStats.publish(copied, merged);
    }

    @Unique
    private void putChanged(Long2ObjectOpenHashMap<ChunkNibbleArray> live, Long2ObjectOpenHashMap<ChunkNibbleArray> into) {
        for (LongIterator it = middleearth$changed.iterator(); it.hasNext(); ) {
            long pos = it.nextLong();
            ChunkNibbleArray array = live.get(pos);
            into.put(pos, array != null ? array : LayeredLightMap.REMOVED);
        }
    }
}

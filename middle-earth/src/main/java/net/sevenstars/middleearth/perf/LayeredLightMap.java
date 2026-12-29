package net.sevenstars.middleearth.perf;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.world.chunk.ChunkNibbleArray;

/**
 * Read-only light snapshot published by the light thread: a frozen full copy plus a short chain of layers, each
 * holding the sections one publish changed (newest first). Vanilla instead copies every loaded section on each publish
 * (millions of entries with many players about), which was about 45% of all server allocation; a single merged change
 * map would still be copied whole on every publish. Readers only ever call get on a snapshot. With ShardedNibbleMap
 * each region of a map has one of these, inside a ShardedSnapshot.
 */
public final class LayeredLightMap extends Long2ObjectOpenHashMap<ChunkNibbleArray> {
    // marks a section removed since the full copy
    public static final ChunkNibbleArray REMOVED = new ChunkNibbleArray();

    public final Long2ObjectOpenHashMap<ChunkNibbleArray> base;
    /** The sections this layer's publish changed. */
    public final Long2ObjectOpenHashMap<ChunkNibbleArray> changes;
    /** The previous publish's layer, or null when this one sits directly on the base. */
    public final LayeredLightMap older;
    /** Layers from this one down to the base. */
    public final int depth;
    /** Entries across every layer down to the base (a section changed twice counts twice). */
    public final int totalChanges;
    /** Sections changed since the base, each counted once. */
    public final int distinctChanges;
    /** A running mean of the changes per publish, for the rebuild point (see ShardedNibbleMap); 0 where unused. */
    public final double meanChanges;

    public LayeredLightMap(Long2ObjectOpenHashMap<ChunkNibbleArray> base, Long2ObjectOpenHashMap<ChunkNibbleArray> changes, LayeredLightMap older) {
        this(base, changes, older, changes.size() + (older == null ? 0 : older.distinctChanges), 0);
    }

    public LayeredLightMap(Long2ObjectOpenHashMap<ChunkNibbleArray> base, Long2ObjectOpenHashMap<ChunkNibbleArray> changes, LayeredLightMap older,
                           int distinctChanges, double meanChanges) {
        super(0);
        this.base = base;
        this.changes = changes;
        this.older = older;
        this.depth = older == null ? 1 : older.depth + 1;
        this.totalChanges = changes.size() + (older == null ? 0 : older.totalChanges);
        this.distinctChanges = distinctChanges;
        this.meanChanges = meanChanges;
    }

    /** Whether any layer above the base holds this section. */
    public boolean changedSinceBase(long pos) {
        for (LayeredLightMap layer = this; layer != null; layer = layer.older)
            if (layer.changes.containsKey(pos)) return true;
        return false;
    }

    @Override
    public ChunkNibbleArray get(long pos) {
        if (LightStats.ON) return getTimed(pos, LightStats.sample() ? System.nanoTime() : -1);
        return find(pos);
    }

    /** get without the stats. */
    public ChunkNibbleArray find(long pos) {
        for (LayeredLightMap layer = this; layer != null; layer = layer.older) {
            ChunkNibbleArray changed = layer.changes.get(pos);
            if (changed != null) return changed == REMOVED ? null : changed;
        }
        return base.get(pos);
    }

    /** get, counted in the stats, with its time from start when start is not -1 (a sampled lookup). */
    public ChunkNibbleArray getTimed(long pos, long start) {
        int layers = 0;
        ChunkNibbleArray found = null;
        boolean decided = false;
        for (LayeredLightMap layer = this; layer != null && !decided; layer = layer.older) {
            layers++;
            ChunkNibbleArray changed = layer.changes.get(pos);
            if (changed != null) {
                found = changed == REMOVED ? null : changed;
                decided = true;
            }
        }
        if (!decided) found = base.get(pos);
        LightStats.lookup(layers, start < 0 ? -1 : System.nanoTime() - start);
        return found;
    }

    @Override
    public boolean containsKey(long pos) {
        return get(pos) != null;
    }

    @Override
    public ChunkNibbleArray getOrDefault(long pos, ChunkNibbleArray fallback) {
        ChunkNibbleArray array = get(pos);
        return array != null ? array : fallback;
    }

    /** Every layer's changes in one map, newest winning; REMOVED marks stay. */
    public Long2ObjectOpenHashMap<ChunkNibbleArray> mergedChanges() {
        Long2ObjectOpenHashMap<ChunkNibbleArray> merged = new Long2ObjectOpenHashMap<>(totalChanges);
        applyOldestFirst(this, merged, true);
        return merged;
    }

    // a copy of a snapshot is a plain map again
    @Override
    public Long2ObjectOpenHashMap<ChunkNibbleArray> clone() {
        Long2ObjectOpenHashMap<ChunkNibbleArray> flat = base.clone();
        applyOldestFirst(this, flat, false);
        return flat;
    }

    private static void applyOldestFirst(LayeredLightMap layer, Long2ObjectOpenHashMap<ChunkNibbleArray> into, boolean keepRemoved) {
        if (layer.older != null) applyOldestFirst(layer.older, into, keepRemoved);
        layer.changes.long2ObjectEntrySet().fastForEach(e -> {
            if (e.getValue() == REMOVED && !keepRemoved) into.remove(e.getLongKey());
            else into.put(e.getLongKey(), e.getValue());
        });
    }

    @Override
    public ChunkNibbleArray put(long pos, ChunkNibbleArray array) {
        throw new UnsupportedOperationException("light snapshots are read-only");
    }

    @Override
    public ChunkNibbleArray remove(long pos) {
        throw new UnsupportedOperationException("light snapshots are read-only");
    }
}

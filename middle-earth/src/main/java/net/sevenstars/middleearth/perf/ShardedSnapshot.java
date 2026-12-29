package net.sevenstars.middleearth.perf;

import it.unimi.dsi.fastutil.bytes.Byte2LongFunction;
import it.unimi.dsi.fastutil.bytes.Byte2ObjectFunction;
import it.unimi.dsi.fastutil.chars.Char2LongFunction;
import it.unimi.dsi.fastutil.chars.Char2ObjectFunction;
import it.unimi.dsi.fastutil.doubles.Double2LongFunction;
import it.unimi.dsi.fastutil.doubles.Double2ObjectFunction;
import it.unimi.dsi.fastutil.floats.Float2LongFunction;
import it.unimi.dsi.fastutil.floats.Float2ObjectFunction;
import it.unimi.dsi.fastutil.ints.Int2LongFunction;
import it.unimi.dsi.fastutil.ints.Int2ObjectFunction;
import it.unimi.dsi.fastutil.longs.Long2ByteFunction;
import it.unimi.dsi.fastutil.longs.Long2CharFunction;
import it.unimi.dsi.fastutil.longs.Long2DoubleFunction;
import it.unimi.dsi.fastutil.longs.Long2FloatFunction;
import it.unimi.dsi.fastutil.longs.Long2IntFunction;
import it.unimi.dsi.fastutil.longs.Long2LongFunction;
import it.unimi.dsi.fastutil.longs.Long2ObjectFunction;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ReferenceFunction;
import it.unimi.dsi.fastutil.longs.Long2ShortFunction;
import it.unimi.dsi.fastutil.longs.LongObjectBiConsumer;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.objects.Object2ByteFunction;
import it.unimi.dsi.fastutil.objects.Object2CharFunction;
import it.unimi.dsi.fastutil.objects.Object2DoubleFunction;
import it.unimi.dsi.fastutil.objects.Object2FloatFunction;
import it.unimi.dsi.fastutil.objects.Object2IntFunction;
import it.unimi.dsi.fastutil.objects.Object2LongFunction;
import it.unimi.dsi.fastutil.objects.Object2ObjectFunction;
import it.unimi.dsi.fastutil.objects.Object2ReferenceFunction;
import it.unimi.dsi.fastutil.objects.Object2ShortFunction;
import it.unimi.dsi.fastutil.objects.ObjectCollection;
import it.unimi.dsi.fastutil.objects.ObjectSet;
import it.unimi.dsi.fastutil.objects.Reference2LongFunction;
import it.unimi.dsi.fastutil.objects.Reference2ObjectFunction;
import it.unimi.dsi.fastutil.shorts.Short2LongFunction;
import it.unimi.dsi.fastutil.shorts.Short2ObjectFunction;
import net.minecraft.world.chunk.ChunkNibbleArray;

import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.LongFunction;

/**
 * A published light map from ShardedNibbleMap: an immutable directory from region to that region's frozen
 * LayeredLightMap. Nothing in it is changed after publishing, so any thread may read it; the light thread replaces it
 * whole. Readers only call get (and containsKey, getOrDefault); clone gives a plain map. Any other read is served from
 * a plain copy and counted (in gametests, strict, it throws), and writes throw: it is read-only.
 */
public final class ShardedSnapshot extends Long2ObjectOpenHashMap<ChunkNibbleArray> {
    final Long2ObjectOpenHashMap<LayeredLightMap> shards;
    private final boolean strict;

    ShardedSnapshot(Long2ObjectOpenHashMap<LayeredLightMap> shards, boolean strict) {
        super(0);
        this.shards = shards;
        this.strict = strict;
    }

    /** The published shard of a region, or null; for tests. */
    public LayeredLightMap shard(long region) {
        return shards.get(region);
    }

    @Override
    public ChunkNibbleArray get(long pos) {
        long start = LightStats.ON && LightStats.sample() ? System.nanoTime() : -1;
        LayeredLightMap shard = shards.get(ShardedNibbleMap.regionKey(pos));
        if (LightStats.ON) {
            if (shard != null) return shard.getTimed(pos, start);
            LightStats.lookup(0, start < 0 ? -1 : System.nanoTime() - start);
            return null;
        }
        return shard == null ? null : shard.find(pos);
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

    @Override
    public ChunkNibbleArray defaultReturnValue() {
        return null;
    }

    // a copy of a snapshot is a plain map again
    @Override
    public Long2ObjectOpenHashMap<ChunkNibbleArray> clone() {
        Long2ObjectOpenHashMap<ChunkNibbleArray> flat = new Long2ObjectOpenHashMap<>();
        for (LayeredLightMap shard : shards.values()) flat.putAll(shard.clone());
        return flat;
    }

    // a read with no sharded form: served from a plain copy, counted
    private Long2ObjectOpenHashMap<ChunkNibbleArray> flat(String method) {
        if (strict) throw new IllegalStateException("ShardedSnapshot." + method + " has no sharded form");
        LightStats.snapshotIteration();
        return clone();
    }

    private static UnsupportedOperationException readOnly() {
        return new UnsupportedOperationException("light snapshots are read-only");
    }

    // every other public method: a plain copy's, or read-only

    @Override
    public <W> Function<Long, W> andThen(Function<? super ChunkNibbleArray, ? extends W> a0) {
        return flat("andThen").andThen(a0);
    }

    @Override
    public Long2ByteFunction andThenByte(Object2ByteFunction<ChunkNibbleArray> a0) {
        return flat("andThenByte").andThenByte(a0);
    }

    @Override
    public Long2CharFunction andThenChar(Object2CharFunction<ChunkNibbleArray> a0) {
        return flat("andThenChar").andThenChar(a0);
    }

    @Override
    public Long2DoubleFunction andThenDouble(Object2DoubleFunction<ChunkNibbleArray> a0) {
        return flat("andThenDouble").andThenDouble(a0);
    }

    @Override
    public Long2FloatFunction andThenFloat(Object2FloatFunction<ChunkNibbleArray> a0) {
        return flat("andThenFloat").andThenFloat(a0);
    }

    @Override
    public Long2IntFunction andThenInt(Object2IntFunction<ChunkNibbleArray> a0) {
        return flat("andThenInt").andThenInt(a0);
    }

    @Override
    public Long2LongFunction andThenLong(Object2LongFunction<ChunkNibbleArray> a0) {
        return flat("andThenLong").andThenLong(a0);
    }

    @Override
    public <T> Long2ObjectFunction<T> andThenObject(Object2ObjectFunction<? super ChunkNibbleArray, ? extends T> a0) {
        return flat("andThenObject").andThenObject(a0);
    }

    @Override
    public <T> Long2ReferenceFunction<T> andThenReference(Object2ReferenceFunction<? super ChunkNibbleArray, ? extends T> a0) {
        return flat("andThenReference").andThenReference(a0);
    }

    @Override
    public Long2ShortFunction andThenShort(Object2ShortFunction<ChunkNibbleArray> a0) {
        return flat("andThenShort").andThenShort(a0);
    }

    @Override
    public ChunkNibbleArray apply(long a0) {
        return flat("apply").apply(a0);
    }

    @Override
    public ChunkNibbleArray apply(Long a0) {
        return flat("apply").apply(a0);
    }

    @Override
    public void clear() {
        throw readOnly();
    }

    @Override
    public <T> Function<T, ChunkNibbleArray> compose(Function<? super T, ? extends Long> a0) {
        return flat("compose").compose(a0);
    }

    @Override
    public Byte2ObjectFunction<ChunkNibbleArray> composeByte(Byte2LongFunction a0) {
        return flat("composeByte").composeByte(a0);
    }

    @Override
    public Char2ObjectFunction<ChunkNibbleArray> composeChar(Char2LongFunction a0) {
        return flat("composeChar").composeChar(a0);
    }

    @Override
    public Double2ObjectFunction<ChunkNibbleArray> composeDouble(Double2LongFunction a0) {
        return flat("composeDouble").composeDouble(a0);
    }

    @Override
    public Float2ObjectFunction<ChunkNibbleArray> composeFloat(Float2LongFunction a0) {
        return flat("composeFloat").composeFloat(a0);
    }

    @Override
    public Int2ObjectFunction<ChunkNibbleArray> composeInt(Int2LongFunction a0) {
        return flat("composeInt").composeInt(a0);
    }

    @Override
    public Long2ObjectFunction<ChunkNibbleArray> composeLong(Long2LongFunction a0) {
        return flat("composeLong").composeLong(a0);
    }

    @Override
    public <T> Object2ObjectFunction<T, ChunkNibbleArray> composeObject(Object2LongFunction<? super T> a0) {
        return flat("composeObject").composeObject(a0);
    }

    @Override
    public <T> Reference2ObjectFunction<T, ChunkNibbleArray> composeReference(Reference2LongFunction<? super T> a0) {
        return flat("composeReference").composeReference(a0);
    }

    @Override
    public Short2ObjectFunction<ChunkNibbleArray> composeShort(Short2LongFunction a0) {
        return flat("composeShort").composeShort(a0);
    }

    @Override
    public ChunkNibbleArray compute(long a0, BiFunction<? super Long, ? super ChunkNibbleArray, ? extends ChunkNibbleArray> a1) {
        throw readOnly();
    }

    @Override
    public ChunkNibbleArray computeIfAbsent(long a0, Long2ObjectFunction<? extends ChunkNibbleArray> a1) {
        throw readOnly();
    }

    @Override
    public ChunkNibbleArray computeIfAbsent(long a0, LongFunction<? extends ChunkNibbleArray> a1) {
        throw readOnly();
    }

    @Override
    public ChunkNibbleArray computeIfAbsentPartial(long a0, Long2ObjectFunction<? extends ChunkNibbleArray> a1) {
        throw readOnly();
    }

    @Override
    public ChunkNibbleArray computeIfPresent(long a0, BiFunction<? super Long, ? super ChunkNibbleArray, ? extends ChunkNibbleArray> a1) {
        throw readOnly();
    }

    @Override
    public boolean containsKey(Object a0) {
        return flat("containsKey").containsKey(a0);
    }

    @Override
    public boolean containsValue(Object a0) {
        return flat("containsValue").containsValue(a0);
    }

    @Override
    public void defaultReturnValue(ChunkNibbleArray a0) {
        throw readOnly();
    }

    @Override
    public void ensureCapacity(int a0) {
        throw readOnly();
    }

    @Override
    public ObjectSet<Map.Entry<Long, ChunkNibbleArray>> entrySet() {
        return flat("entrySet").entrySet();
    }

    @Override
    public boolean equals(Object a0) {
        return flat("equals").equals(a0);
    }

    @Override
    public void forEach(LongObjectBiConsumer<? super ChunkNibbleArray> a0) {
        flat("forEach").forEach(a0);
    }

    @Override
    public void forEach(BiConsumer<? super Long, ? super ChunkNibbleArray> a0) {
        flat("forEach").forEach(a0);
    }

    @Override
    public ChunkNibbleArray get(Object a0) {
        return flat("get").get(a0);
    }

    @Override
    public ChunkNibbleArray getOrDefault(Object a0, ChunkNibbleArray a1) {
        return flat("getOrDefault").getOrDefault(a0, a1);
    }

    @Override
    public int hashCode() {
        return flat("hashCode").hashCode();
    }

    @Override
    public boolean isEmpty() {
        return flat("isEmpty").isEmpty();
    }

    @Override
    public LongSet keySet() {
        return flat("keySet").keySet();
    }

    @Override
    public Long2ObjectMap.FastEntrySet<ChunkNibbleArray> long2ObjectEntrySet() {
        return flat("long2ObjectEntrySet").long2ObjectEntrySet();
    }

    @Override
    public ChunkNibbleArray merge(long a0, ChunkNibbleArray a1, BiFunction<? super ChunkNibbleArray, ? super ChunkNibbleArray, ? extends ChunkNibbleArray> a2) {
        throw readOnly();
    }

    @Override
    public ChunkNibbleArray put(long a0, ChunkNibbleArray a1) {
        throw readOnly();
    }

    @Override
    public ChunkNibbleArray put(Long a0, ChunkNibbleArray a1) {
        throw readOnly();
    }

    @Override
    public void putAll(Map<? extends Long, ? extends ChunkNibbleArray> a0) {
        throw readOnly();
    }

    @Override
    public ChunkNibbleArray putIfAbsent(long a0, ChunkNibbleArray a1) {
        throw readOnly();
    }

    @Override
    public ChunkNibbleArray remove(long a0) {
        throw readOnly();
    }

    @Override
    public boolean remove(long a0, Object a1) {
        throw readOnly();
    }

    @Override
    public ChunkNibbleArray remove(Object a0) {
        throw readOnly();
    }

    @Override
    public ChunkNibbleArray replace(long a0, ChunkNibbleArray a1) {
        throw readOnly();
    }

    @Override
    public boolean replace(long a0, ChunkNibbleArray a1, ChunkNibbleArray a2) {
        throw readOnly();
    }

    @Override
    public int size() {
        return flat("size").size();
    }

    @Override
    public String toString() {
        return flat("toString").toString();
    }

    @Override
    public boolean trim() {
        throw readOnly();
    }

    @Override
    public boolean trim(int a0) {
        throw readOnly();
    }

    @Override
    public ObjectCollection<ChunkNibbleArray> values() {
        return flat("values").values();
    }

    @Override
    public ChunkNibbleArray putIfAbsent(Long a0, ChunkNibbleArray a1) {
        throw readOnly();
    }

    @Override
    public boolean remove(Object a0, Object a1) {
        throw readOnly();
    }

    @Override
    public boolean replace(Long a0, ChunkNibbleArray a1, ChunkNibbleArray a2) {
        throw readOnly();
    }

    @Override
    public ChunkNibbleArray replace(Long a0, ChunkNibbleArray a1) {
        throw readOnly();
    }

    @Override
    public ChunkNibbleArray computeIfAbsent(Long a0, Function<? super Long, ? extends ChunkNibbleArray> a1) {
        throw readOnly();
    }

    @Override
    public ChunkNibbleArray computeIfPresent(Long a0, BiFunction<? super Long, ? super ChunkNibbleArray, ? extends ChunkNibbleArray> a1) {
        throw readOnly();
    }

    @Override
    public ChunkNibbleArray compute(Long a0, BiFunction<? super Long, ? super ChunkNibbleArray, ? extends ChunkNibbleArray> a1) {
        throw readOnly();
    }

    @Override
    public ChunkNibbleArray merge(Long a0, ChunkNibbleArray a1, BiFunction<? super ChunkNibbleArray, ? super ChunkNibbleArray, ? extends ChunkNibbleArray> a2) {
        throw readOnly();
    }

    @Override
    public void replaceAll(BiFunction<? super Long, ? super ChunkNibbleArray, ? extends ChunkNibbleArray> a0) {
        throw readOnly();
    }
}

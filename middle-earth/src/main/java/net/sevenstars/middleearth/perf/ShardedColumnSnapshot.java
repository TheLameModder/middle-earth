package net.sevenstars.middleearth.perf;

import it.unimi.dsi.fastutil.bytes.Byte2IntFunction;
import it.unimi.dsi.fastutil.bytes.Byte2LongFunction;
import it.unimi.dsi.fastutil.chars.Char2IntFunction;
import it.unimi.dsi.fastutil.chars.Char2LongFunction;
import it.unimi.dsi.fastutil.doubles.Double2IntFunction;
import it.unimi.dsi.fastutil.doubles.Double2LongFunction;
import it.unimi.dsi.fastutil.floats.Float2IntFunction;
import it.unimi.dsi.fastutil.floats.Float2LongFunction;
import it.unimi.dsi.fastutil.ints.Int2ByteFunction;
import it.unimi.dsi.fastutil.ints.Int2CharFunction;
import it.unimi.dsi.fastutil.ints.Int2DoubleFunction;
import it.unimi.dsi.fastutil.ints.Int2FloatFunction;
import it.unimi.dsi.fastutil.ints.Int2IntFunction;
import it.unimi.dsi.fastutil.ints.Int2LongFunction;
import it.unimi.dsi.fastutil.ints.Int2ObjectFunction;
import it.unimi.dsi.fastutil.ints.Int2ReferenceFunction;
import it.unimi.dsi.fastutil.ints.Int2ShortFunction;
import it.unimi.dsi.fastutil.ints.IntCollection;
import it.unimi.dsi.fastutil.longs.Long2ByteFunction;
import it.unimi.dsi.fastutil.longs.Long2CharFunction;
import it.unimi.dsi.fastutil.longs.Long2DoubleFunction;
import it.unimi.dsi.fastutil.longs.Long2FloatFunction;
import it.unimi.dsi.fastutil.longs.Long2IntFunction;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongFunction;
import it.unimi.dsi.fastutil.longs.Long2ObjectFunction;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ReferenceFunction;
import it.unimi.dsi.fastutil.longs.Long2ShortFunction;
import it.unimi.dsi.fastutil.longs.LongIntBiConsumer;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.objects.Object2IntFunction;
import it.unimi.dsi.fastutil.objects.Object2LongFunction;
import it.unimi.dsi.fastutil.objects.ObjectSet;
import it.unimi.dsi.fastutil.objects.Reference2IntFunction;
import it.unimi.dsi.fastutil.objects.Reference2LongFunction;
import it.unimi.dsi.fastutil.shorts.Short2IntFunction;
import it.unimi.dsi.fastutil.shorts.Short2LongFunction;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.IntBinaryOperator;
import java.util.function.LongFunction;
import java.util.function.LongToIntFunction;

/**
 * A published sky column map from ShardedColumnMap: an immutable directory from region to that region's frozen table,
 * all with the live map's default. Nothing in it changes after publishing, so any thread may read it. Readers call
 * get (and containsKey, getOrDefault, defaultReturnValue); vanilla's Data constructor also sets the default it
 * already has, which is allowed. clone gives a plain map. Any other read is served from a plain copy and counted (in
 * gametests, strict, it throws), and writes throw: it is read-only.
 */
public final class ShardedColumnSnapshot extends Long2IntOpenHashMap {
    final Long2ObjectOpenHashMap<Long2IntOpenHashMap> shards;
    private final int columns;
    private final int defaultValue;
    private final boolean strict;

    ShardedColumnSnapshot(Long2ObjectOpenHashMap<Long2IntOpenHashMap> shards, int columns, int defaultValue, boolean strict) {
        super(0);
        super.defaultReturnValue(defaultValue);
        this.shards = shards;
        this.columns = columns;
        this.defaultValue = defaultValue;
        this.strict = strict;
    }

    /** Regions in the directory; for tests. */
    public int shardCount() {
        return shards.size();
    }

    /** The frozen table of a region, or null; for tests. */
    public Long2IntOpenHashMap shard(long region) {
        return shards.get(region);
    }

    @Override
    public int get(long column) {
        if (!LightStats.ON) return find(column);
        long start = LightStats.sample() ? System.nanoTime() : -1;
        int top = find(column);
        LightStats.columnLookup(start < 0 ? -1 : System.nanoTime() - start);
        return top;
    }

    private int find(long column) {
        Long2IntOpenHashMap shard = shards.get(ShardedNibbleMap.regionKey(column));
        // a reused shard may hold an older default, so a missing column reads this snapshot's own
        return shard == null ? defaultValue : shard.getOrDefault(column, defaultValue);
    }

    @Override
    public boolean containsKey(long column) {
        Long2IntOpenHashMap shard = shards.get(ShardedNibbleMap.regionKey(column));
        return shard != null && shard.containsKey(column);
    }

    @Override
    public int getOrDefault(long column, int fallback) {
        Long2IntOpenHashMap shard = shards.get(ShardedNibbleMap.regionKey(column));
        return shard == null ? fallback : shard.getOrDefault(column, fallback);
    }

    @Override
    public int defaultReturnValue() {
        return defaultValue;
    }

    @Override
    public void defaultReturnValue(int value) {
        if (value != defaultValue) throw readOnly();
    }

    @Override
    public int size() {
        return columns;
    }

    @Override
    public boolean isEmpty() {
        return columns == 0;
    }

    // a copy of a snapshot is a plain map again
    @Override
    public Long2IntOpenHashMap clone() {
        Long2IntOpenHashMap flat = new Long2IntOpenHashMap(columns);
        flat.defaultReturnValue(defaultValue);
        for (Long2IntOpenHashMap shard : shards.values()) flat.putAll(shard);
        return flat;
    }

    // a read with no sharded form: served from a plain copy, counted
    private Long2IntOpenHashMap flat(String method) {
        if (strict) throw new IllegalStateException("ShardedColumnSnapshot." + method + " has no sharded form");
        LightStats.snapshotIteration();
        return clone();
    }

    private static UnsupportedOperationException readOnly() {
        return new UnsupportedOperationException("light snapshots are read-only");
    }

    // every other public method: a plain copy's, or read-only

    @Override
    public int addTo(long a0, int a1) {
        throw readOnly();
    }

    @Override
    public <T> Function<Long, T> andThen(Function<? super Integer, ? extends T> a0) {
        return flat("andThen").andThen(a0);
    }

    @Override
    public Long2ByteFunction andThenByte(Int2ByteFunction a0) {
        return flat("andThenByte").andThenByte(a0);
    }

    @Override
    public Long2CharFunction andThenChar(Int2CharFunction a0) {
        return flat("andThenChar").andThenChar(a0);
    }

    @Override
    public Long2DoubleFunction andThenDouble(Int2DoubleFunction a0) {
        return flat("andThenDouble").andThenDouble(a0);
    }

    @Override
    public Long2FloatFunction andThenFloat(Int2FloatFunction a0) {
        return flat("andThenFloat").andThenFloat(a0);
    }

    @Override
    public Long2IntFunction andThenInt(Int2IntFunction a0) {
        return flat("andThenInt").andThenInt(a0);
    }

    @Override
    public Long2LongFunction andThenLong(Int2LongFunction a0) {
        return flat("andThenLong").andThenLong(a0);
    }

    @Override
    public <T> Long2ObjectFunction<T> andThenObject(Int2ObjectFunction<? extends T> a0) {
        return flat("andThenObject").andThenObject(a0);
    }

    @Override
    public <T> Long2ReferenceFunction<T> andThenReference(Int2ReferenceFunction<? extends T> a0) {
        return flat("andThenReference").andThenReference(a0);
    }

    @Override
    public Long2ShortFunction andThenShort(Int2ShortFunction a0) {
        return flat("andThenShort").andThenShort(a0);
    }

    @Override
    public Integer apply(Long a0) {
        return flat("apply").apply(a0);
    }

    @Override
    public int applyAsInt(long a0) {
        return flat("applyAsInt").applyAsInt(a0);
    }

    @Override
    public void clear() {
        throw readOnly();
    }

    @Override
    public <T> Function<T, Integer> compose(Function<? super T, ? extends Long> a0) {
        return flat("compose").compose(a0);
    }

    @Override
    public Byte2IntFunction composeByte(Byte2LongFunction a0) {
        return flat("composeByte").composeByte(a0);
    }

    @Override
    public Char2IntFunction composeChar(Char2LongFunction a0) {
        return flat("composeChar").composeChar(a0);
    }

    @Override
    public Double2IntFunction composeDouble(Double2LongFunction a0) {
        return flat("composeDouble").composeDouble(a0);
    }

    @Override
    public Float2IntFunction composeFloat(Float2LongFunction a0) {
        return flat("composeFloat").composeFloat(a0);
    }

    @Override
    public Int2IntFunction composeInt(Int2LongFunction a0) {
        return flat("composeInt").composeInt(a0);
    }

    @Override
    public Long2IntFunction composeLong(Long2LongFunction a0) {
        return flat("composeLong").composeLong(a0);
    }

    @Override
    public <T> Object2IntFunction<T> composeObject(Object2LongFunction<? super T> a0) {
        return flat("composeObject").composeObject(a0);
    }

    @Override
    public <T> Reference2IntFunction<T> composeReference(Reference2LongFunction<? super T> a0) {
        return flat("composeReference").composeReference(a0);
    }

    @Override
    public Short2IntFunction composeShort(Short2LongFunction a0) {
        return flat("composeShort").composeShort(a0);
    }

    @Override
    public int compute(long a0, BiFunction<? super Long, ? super Integer, ? extends Integer> a1) {
        throw readOnly();
    }

    @Override
    public Integer compute(Long a0, BiFunction<? super Long, ? super Integer, ? extends Integer> a1) {
        throw readOnly();
    }

    @Override
    public int computeIfAbsent(long a0, Long2IntFunction a1) {
        throw readOnly();
    }

    @Override
    public int computeIfAbsent(long a0, LongToIntFunction a1) {
        throw readOnly();
    }

    @Override
    public Integer computeIfAbsent(Long a0, Function<? super Long, ? extends Integer> a1) {
        throw readOnly();
    }

    @Override
    public int computeIfAbsentNullable(long a0, LongFunction<? extends Integer> a1) {
        throw readOnly();
    }

    @Override
    public int computeIfAbsentPartial(long a0, Long2IntFunction a1) {
        throw readOnly();
    }

    @Override
    public int computeIfPresent(long a0, BiFunction<? super Long, ? super Integer, ? extends Integer> a1) {
        throw readOnly();
    }

    @Override
    public Integer computeIfPresent(Long a0, BiFunction<? super Long, ? super Integer, ? extends Integer> a1) {
        throw readOnly();
    }

    @Override
    public boolean containsKey(Object a0) {
        return flat("containsKey").containsKey(a0);
    }

    @Override
    public boolean containsValue(int a0) {
        return flat("containsValue").containsValue(a0);
    }

    @Override
    public boolean containsValue(Object a0) {
        return flat("containsValue").containsValue(a0);
    }

    @Override
    public void ensureCapacity(int a0) {
        throw readOnly();
    }

    @Override
    public ObjectSet<Map.Entry<Long, Integer>> entrySet() {
        return flat("entrySet").entrySet();
    }

    @Override
    public boolean equals(Object a0) {
        return flat("equals").equals(a0);
    }

    @Override
    public void forEach(LongIntBiConsumer a0) {
        flat("forEach").forEach(a0);
    }

    @Override
    public void forEach(BiConsumer<? super Long, ? super Integer> a0) {
        flat("forEach").forEach(a0);
    }

    @Override
    public Integer get(Object a0) {
        return flat("get").get(a0);
    }

    @Override
    public Integer getOrDefault(Object a0, Integer a1) {
        return flat("getOrDefault").getOrDefault(a0, a1);
    }

    @Override
    public int hashCode() {
        return flat("hashCode").hashCode();
    }

    @Override
    public LongSet keySet() {
        return flat("keySet").keySet();
    }

    @Override
    public Long2IntMap.FastEntrySet long2IntEntrySet() {
        return flat("long2IntEntrySet").long2IntEntrySet();
    }

    @Override
    public int merge(long a0, int a1, BiFunction<? super Integer, ? super Integer, ? extends Integer> a2) {
        throw readOnly();
    }

    @Override
    public Integer merge(Long a0, Integer a1, BiFunction<? super Integer, ? super Integer, ? extends Integer> a2) {
        throw readOnly();
    }

    @Override
    public int mergeInt(long a0, int a1, IntBinaryOperator a2) {
        throw readOnly();
    }

    @Override
    public int put(long a0, int a1) {
        throw readOnly();
    }

    @Override
    public Integer put(Long a0, Integer a1) {
        throw readOnly();
    }

    @Override
    public void putAll(Map<? extends Long, ? extends Integer> a0) {
        throw readOnly();
    }

    @Override
    public int putIfAbsent(long a0, int a1) {
        throw readOnly();
    }

    @Override
    public Integer putIfAbsent(Long a0, Integer a1) {
        throw readOnly();
    }

    @Override
    public int remove(long a0) {
        throw readOnly();
    }

    @Override
    public boolean remove(long a0, int a1) {
        throw readOnly();
    }

    @Override
    public Integer remove(Object a0) {
        throw readOnly();
    }

    @Override
    public boolean remove(Object a0, Object a1) {
        throw readOnly();
    }

    @Override
    public int replace(long a0, int a1) {
        throw readOnly();
    }

    @Override
    public boolean replace(long a0, int a1, int a2) {
        throw readOnly();
    }

    @Override
    public Integer replace(Long a0, Integer a1) {
        throw readOnly();
    }

    @Override
    public boolean replace(Long a0, Integer a1, Integer a2) {
        throw readOnly();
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
    public IntCollection values() {
        return flat("values").values();
    }

    @Override
    public void replaceAll(BiFunction<? super Long, ? super Integer, ? extends Integer> a0) {
        throw readOnly();
    }
}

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
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ReferenceFunction;
import it.unimi.dsi.fastutil.longs.Long2ShortFunction;
import it.unimi.dsi.fastutil.longs.LongIntBiConsumer;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.objects.Object2IntFunction;
import it.unimi.dsi.fastutil.objects.Object2LongFunction;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import it.unimi.dsi.fastutil.objects.ObjectSet;
import it.unimi.dsi.fastutil.objects.Reference2IntFunction;
import it.unimi.dsi.fastutil.objects.Reference2LongFunction;
import it.unimi.dsi.fastutil.shorts.Short2IntFunction;
import it.unimi.dsi.fastutil.shorts.Short2LongFunction;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.IntBinaryOperator;
import java.util.function.LongFunction;
import java.util.function.LongToIntFunction;
import net.minecraft.world.chunk.ChunkToNibbleArrayMap;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.mixin.perf.SkyLightDataColumnAccessor;

/**
 * Sky light's column map (packed column to its top section, SkyLightStorage.Data.columnToTopSection) split into one
 * table per 16x16-chunk region, as ShardedNibbleMap does for the section maps. A region holds at most 256 columns,
 * so each table stays a few kilobytes, and a publish copies the region directory plus only the regions that changed
 * (see ShardedColumnSnapshot); vanilla copies the whole map, megabytes with many players about, on every publish.
 * Vanilla only calls get, put, remove and defaultReturnValue on it, and clone to publish. Every other method first
 * flattens the map into the inherited table, logged once; in gametests (strict) it throws instead. Off with
 * lightShards=false. Only the light thread uses a live map.
 */
public final class ShardedColumnMap extends Long2IntOpenHashMap {
    private static final Set<String> LOGGED = ConcurrentHashMap.newKeySet();

    private final Long2ObjectOpenHashMap<Long2IntOpenHashMap> shards = new Long2ObjectOpenHashMap<>();
    // regions changed since the last publish
    private final LongOpenHashSet dirty = new LongOpenHashSet();
    private final boolean strict;
    private int size;
    private boolean flat;
    private ShardedColumnSnapshot published;

    public ShardedColumnMap(int defaultValue, boolean strict) {
        super(0);
        super.defaultReturnValue(defaultValue);
        this.strict = strict;
    }

    /** Installs a sharded column map in a new sky light storage's empty map; anything else is left as it is. */
    public static void install(ChunkToNibbleArrayMap<?> storage) {
        if (!ShardedNibbleMap.ENABLED || !(storage instanceof SkyLightDataColumnAccessor data)) return;
        Long2IntOpenHashMap columns = data.middleearth$columns();
        if (columns.getClass() != Long2IntOpenHashMap.class || !columns.isEmpty()) return;
        data.middleearth$setColumns(new ShardedColumnMap(columns.defaultReturnValue(), ShardedNibbleMap.STRICT));
    }

    public boolean isFlat() {
        return flat;
    }

    @Override
    public int get(long column) {
        if (flat) return super.get(column);
        Long2IntOpenHashMap shard = shards.get(ShardedNibbleMap.regionKey(column));
        return shard == null ? super.defaultReturnValue() : shard.get(column);
    }

    @Override
    public int getOrDefault(long column, int fallback) {
        if (flat) return super.getOrDefault(column, fallback);
        Long2IntOpenHashMap shard = shards.get(ShardedNibbleMap.regionKey(column));
        return shard == null ? fallback : shard.getOrDefault(column, fallback);
    }

    @Override
    public boolean containsKey(long column) {
        if (flat) return super.containsKey(column);
        Long2IntOpenHashMap shard = shards.get(ShardedNibbleMap.regionKey(column));
        return shard != null && shard.containsKey(column);
    }

    @Override
    public int put(long column, int top) {
        if (flat) return super.put(column, top);
        long region = ShardedNibbleMap.regionKey(column);
        Long2IntOpenHashMap shard = shards.get(region);
        if (shard == null) {
            shard = new Long2IntOpenHashMap();
            shard.defaultReturnValue(super.defaultReturnValue());
            shards.put(region, shard);
        }
        if (!shard.containsKey(column)) size++;
        dirty.add(region);
        return shard.put(column, top);
    }

    @Override
    public int remove(long column) {
        if (flat) return super.remove(column);
        long region = ShardedNibbleMap.regionKey(column);
        Long2IntOpenHashMap shard = shards.get(region);
        if (shard == null || !shard.containsKey(column)) return super.defaultReturnValue();
        size--;
        dirty.add(region);
        int old = shard.remove(column);
        if (shard.isEmpty()) shards.remove(region);
        return old;
    }

    @Override
    public int size() {
        return flat ? super.size() : size;
    }

    @Override
    public boolean isEmpty() {
        return size() == 0;
    }

    @Override
    public int defaultReturnValue() {
        return super.defaultReturnValue();
    }

    // vanilla lowers the default each time a lower section loads; every shard takes it, and a publish keeps the one it saw
    @Override
    public void defaultReturnValue(int value) {
        if (value == super.defaultReturnValue()) return;
        super.defaultReturnValue(value);
        for (Long2IntOpenHashMap shard : shards.values()) shard.defaultReturnValue(value);
    }

    /** The next snapshot: the published directory with the regions changed since rebuilt. Light thread. */
    public ShardedColumnSnapshot publish() {
        ShardedColumnSnapshot last = published;
        Long2ObjectOpenHashMap<Long2IntOpenHashMap> directory;
        int copied = 0;
        if (last == null) {
            directory = new Long2ObjectOpenHashMap<>(shards.size());
            for (Long2ObjectMap.Entry<Long2IntOpenHashMap> e : shards.long2ObjectEntrySet()) {
                directory.put(e.getLongKey(), e.getValue().clone());
                copied += e.getValue().size();
            }
        } else {
            directory = last.shards.clone();
            for (LongIterator it = dirty.iterator(); it.hasNext(); ) {
                long region = it.nextLong();
                Long2IntOpenHashMap shard = shards.get(region);
                if (shard == null) {
                    directory.remove(region);
                } else {
                    directory.put(region, shard.clone());
                    copied += shard.size();
                }
            }
        }
        dirty.clear();
        if (LightStats.ON) LightStats.columnPublish(copied, directory.size());
        published = new ShardedColumnSnapshot(directory, size, super.defaultReturnValue(), strict);
        return published;
    }

    // a copy that isn't a publish is a plain map, counted
    @Override
    public Long2IntOpenHashMap clone() {
        LightStats.liveCloned();
        Long2IntOpenHashMap copy = new Long2IntOpenHashMap(size());
        copy.defaultReturnValue(super.defaultReturnValue());
        if (flat) {
            for (ObjectIterator<Long2IntMap.Entry> it = super.long2IntEntrySet().fastIterator(); it.hasNext(); ) {
                Long2IntMap.Entry e = it.next();
                copy.put(e.getLongKey(), e.getIntValue());
            }
        } else {
            for (Long2IntOpenHashMap shard : shards.values()) copy.putAll(shard);
        }
        return copy;
    }

    // moves every column into the inherited table: from here on this is a plain map
    private void flatten(String method) {
        if (flat) return;
        if (strict) throw new IllegalStateException("ShardedColumnMap." + method + " has no sharded form");
        if (LOGGED.add(method))
            MiddleEarth.LOGGER.logWarn("[light] a sky column map was asked for " + method + ", which it has no sharded form of: it runs as one table from now on");
        LightStats.flattened();
        flat = true;
        super.ensureCapacity(size);
        for (Long2IntOpenHashMap shard : shards.values())
            for (ObjectIterator<Long2IntMap.Entry> it = shard.long2IntEntrySet().fastIterator(); it.hasNext(); ) {
                Long2IntMap.Entry e = it.next();
                super.put(e.getLongKey(), e.getIntValue());
            }
        shards.clear();
        dirty.clear();
        size = 0;
        published = null;
    }

    // every other public method: flatten, then the plain map's own

    @Override
    public int addTo(long a0, int a1) {
        flatten("addTo"); return super.addTo(a0, a1);
    }

    @Override
    public <T> Function<Long, T> andThen(Function<? super Integer, ? extends T> a0) {
        flatten("andThen"); return super.andThen(a0);
    }

    @Override
    public Long2ByteFunction andThenByte(Int2ByteFunction a0) {
        flatten("andThenByte"); return super.andThenByte(a0);
    }

    @Override
    public Long2CharFunction andThenChar(Int2CharFunction a0) {
        flatten("andThenChar"); return super.andThenChar(a0);
    }

    @Override
    public Long2DoubleFunction andThenDouble(Int2DoubleFunction a0) {
        flatten("andThenDouble"); return super.andThenDouble(a0);
    }

    @Override
    public Long2FloatFunction andThenFloat(Int2FloatFunction a0) {
        flatten("andThenFloat"); return super.andThenFloat(a0);
    }

    @Override
    public Long2IntFunction andThenInt(Int2IntFunction a0) {
        flatten("andThenInt"); return super.andThenInt(a0);
    }

    @Override
    public Long2LongFunction andThenLong(Int2LongFunction a0) {
        flatten("andThenLong"); return super.andThenLong(a0);
    }

    @Override
    public <T> Long2ObjectFunction<T> andThenObject(Int2ObjectFunction<? extends T> a0) {
        flatten("andThenObject"); return super.andThenObject(a0);
    }

    @Override
    public <T> Long2ReferenceFunction<T> andThenReference(Int2ReferenceFunction<? extends T> a0) {
        flatten("andThenReference"); return super.andThenReference(a0);
    }

    @Override
    public Long2ShortFunction andThenShort(Int2ShortFunction a0) {
        flatten("andThenShort"); return super.andThenShort(a0);
    }

    @Override
    public Integer apply(Long a0) {
        flatten("apply"); return super.apply(a0);
    }

    @Override
    public int applyAsInt(long a0) {
        flatten("applyAsInt"); return super.applyAsInt(a0);
    }

    @Override
    public void clear() {
        flatten("clear"); super.clear();
    }

    @Override
    public <T> Function<T, Integer> compose(Function<? super T, ? extends Long> a0) {
        flatten("compose"); return super.compose(a0);
    }

    @Override
    public Byte2IntFunction composeByte(Byte2LongFunction a0) {
        flatten("composeByte"); return super.composeByte(a0);
    }

    @Override
    public Char2IntFunction composeChar(Char2LongFunction a0) {
        flatten("composeChar"); return super.composeChar(a0);
    }

    @Override
    public Double2IntFunction composeDouble(Double2LongFunction a0) {
        flatten("composeDouble"); return super.composeDouble(a0);
    }

    @Override
    public Float2IntFunction composeFloat(Float2LongFunction a0) {
        flatten("composeFloat"); return super.composeFloat(a0);
    }

    @Override
    public Int2IntFunction composeInt(Int2LongFunction a0) {
        flatten("composeInt"); return super.composeInt(a0);
    }

    @Override
    public Long2IntFunction composeLong(Long2LongFunction a0) {
        flatten("composeLong"); return super.composeLong(a0);
    }

    @Override
    public <T> Object2IntFunction<T> composeObject(Object2LongFunction<? super T> a0) {
        flatten("composeObject"); return super.composeObject(a0);
    }

    @Override
    public <T> Reference2IntFunction<T> composeReference(Reference2LongFunction<? super T> a0) {
        flatten("composeReference"); return super.composeReference(a0);
    }

    @Override
    public Short2IntFunction composeShort(Short2LongFunction a0) {
        flatten("composeShort"); return super.composeShort(a0);
    }

    @Override
    public int compute(long a0, BiFunction<? super Long, ? super Integer, ? extends Integer> a1) {
        flatten("compute"); return super.compute(a0, a1);
    }

    @Override
    public Integer compute(Long a0, BiFunction<? super Long, ? super Integer, ? extends Integer> a1) {
        flatten("compute"); return super.compute(a0, a1);
    }

    @Override
    public int computeIfAbsent(long a0, Long2IntFunction a1) {
        flatten("computeIfAbsent"); return super.computeIfAbsent(a0, a1);
    }

    @Override
    public int computeIfAbsent(long a0, LongToIntFunction a1) {
        flatten("computeIfAbsent"); return super.computeIfAbsent(a0, a1);
    }

    @Override
    public Integer computeIfAbsent(Long a0, Function<? super Long, ? extends Integer> a1) {
        flatten("computeIfAbsent"); return super.computeIfAbsent(a0, a1);
    }

    @Override
    public int computeIfAbsentNullable(long a0, LongFunction<? extends Integer> a1) {
        flatten("computeIfAbsentNullable"); return super.computeIfAbsentNullable(a0, a1);
    }

    @Override
    public int computeIfAbsentPartial(long a0, Long2IntFunction a1) {
        flatten("computeIfAbsentPartial"); return super.computeIfAbsentPartial(a0, a1);
    }

    @Override
    public int computeIfPresent(long a0, BiFunction<? super Long, ? super Integer, ? extends Integer> a1) {
        flatten("computeIfPresent"); return super.computeIfPresent(a0, a1);
    }

    @Override
    public Integer computeIfPresent(Long a0, BiFunction<? super Long, ? super Integer, ? extends Integer> a1) {
        flatten("computeIfPresent"); return super.computeIfPresent(a0, a1);
    }

    @Override
    public boolean containsKey(Object a0) {
        flatten("containsKey"); return super.containsKey(a0);
    }

    @Override
    public boolean containsValue(int a0) {
        flatten("containsValue"); return super.containsValue(a0);
    }

    @Override
    public boolean containsValue(Object a0) {
        flatten("containsValue"); return super.containsValue(a0);
    }

    @Override
    public void ensureCapacity(int a0) {
        flatten("ensureCapacity"); super.ensureCapacity(a0);
    }

    @Override
    public ObjectSet<Map.Entry<Long, Integer>> entrySet() {
        flatten("entrySet"); return super.entrySet();
    }

    @Override
    public boolean equals(Object a0) {
        flatten("equals"); return super.equals(a0);
    }

    @Override
    public void forEach(LongIntBiConsumer a0) {
        flatten("forEach"); super.forEach(a0);
    }

    @Override
    public void forEach(BiConsumer<? super Long, ? super Integer> a0) {
        flatten("forEach"); super.forEach(a0);
    }

    @Override
    public Integer get(Object a0) {
        flatten("get"); return super.get(a0);
    }

    @Override
    public Integer getOrDefault(Object a0, Integer a1) {
        flatten("getOrDefault"); return super.getOrDefault(a0, a1);
    }

    @Override
    public int hashCode() {
        flatten("hashCode"); return super.hashCode();
    }

    @Override
    public LongSet keySet() {
        flatten("keySet"); return super.keySet();
    }

    @Override
    public Long2IntMap.FastEntrySet long2IntEntrySet() {
        flatten("long2IntEntrySet"); return super.long2IntEntrySet();
    }

    @Override
    public int merge(long a0, int a1, BiFunction<? super Integer, ? super Integer, ? extends Integer> a2) {
        flatten("merge"); return super.merge(a0, a1, a2);
    }

    @Override
    public Integer merge(Long a0, Integer a1, BiFunction<? super Integer, ? super Integer, ? extends Integer> a2) {
        flatten("merge"); return super.merge(a0, a1, a2);
    }

    @Override
    public int mergeInt(long a0, int a1, IntBinaryOperator a2) {
        flatten("mergeInt"); return super.mergeInt(a0, a1, a2);
    }

    @Override
    public Integer put(Long a0, Integer a1) {
        flatten("put"); return super.put(a0, a1);
    }

    @Override
    public void putAll(Map<? extends Long, ? extends Integer> a0) {
        flatten("putAll"); super.putAll(a0);
    }

    @Override
    public int putIfAbsent(long a0, int a1) {
        flatten("putIfAbsent"); return super.putIfAbsent(a0, a1);
    }

    @Override
    public Integer putIfAbsent(Long a0, Integer a1) {
        flatten("putIfAbsent"); return super.putIfAbsent(a0, a1);
    }

    @Override
    public boolean remove(long a0, int a1) {
        flatten("remove"); return super.remove(a0, a1);
    }

    @Override
    public Integer remove(Object a0) {
        flatten("remove"); return super.remove(a0);
    }

    @Override
    public boolean remove(Object a0, Object a1) {
        flatten("remove"); return super.remove(a0, a1);
    }

    @Override
    public int replace(long a0, int a1) {
        flatten("replace"); return super.replace(a0, a1);
    }

    @Override
    public boolean replace(long a0, int a1, int a2) {
        flatten("replace"); return super.replace(a0, a1, a2);
    }

    @Override
    public Integer replace(Long a0, Integer a1) {
        flatten("replace"); return super.replace(a0, a1);
    }

    @Override
    public boolean replace(Long a0, Integer a1, Integer a2) {
        flatten("replace"); return super.replace(a0, a1, a2);
    }

    @Override
    public String toString() {
        flatten("toString"); return super.toString();
    }

    @Override
    public boolean trim() {
        flatten("trim"); return super.trim();
    }

    @Override
    public boolean trim(int a0) {
        flatten("trim"); return super.trim(a0);
    }

    @Override
    public IntCollection values() {
        flatten("values"); return super.values();
    }

    @Override
    public void replaceAll(BiFunction<? super Long, ? super Integer, ? extends Integer> a0) {
        flatten("replaceAll"); super.replaceAll(a0);
    }
}

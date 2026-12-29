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
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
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
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import it.unimi.dsi.fastutil.objects.ObjectSet;
import it.unimi.dsi.fastutil.objects.Reference2LongFunction;
import it.unimi.dsi.fastutil.objects.Reference2ObjectFunction;
import it.unimi.dsi.fastutil.shorts.Short2LongFunction;
import it.unimi.dsi.fastutil.shorts.Short2ObjectFunction;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.world.BlockView;
import net.minecraft.world.chunk.ChunkNibbleArray;
import net.minecraft.world.chunk.ChunkProvider;
import net.minecraft.world.chunk.ChunkToNibbleArrayMap;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.mixin.perf.ChunkToNibbleArrayMapAccessor;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.LongFunction;

/**
 * A light map (block or sky, server or client) split into one table per 16x16-chunk region, so no table grows past
 * about half a megabyte and a publish rebuilds or layers only the regions that changed (see ShardedSnapshot). It is
 * put in the place of ChunkToNibbleArrayMap's own map, whose code only calls get, put, containsKey, remove and clone;
 * those, with size, isEmpty and getOrDefault, run on the shards. Every other method first flattens the map: its
 * sections move into the inherited table, it is logged once, and from then on it is a plain map, as without this
 * class. An unexpected caller costs speed, never correctness. In gametests (strict) such a call throws instead, and a
 * test checks by reflection that every public method of the map types has an override here.
 * Off with lightShards=false in the perf settings. Only the light thread uses a live map.
 */
public final class ShardedNibbleMap extends Long2ObjectOpenHashMap<ChunkNibbleArray> {
    public static final boolean ENABLED = PerfSettings.flag("lightShards", true);
    /** Set for gametests: a call with no sharded form throws rather than flattening. */
    public static final boolean STRICT = PerfSettings.flag("lightShardsStrict", false);
    /** Regions are 16 chunks a side. */
    public static final int REGION_SHIFT = 4;
    // a shard's largest table, at 8 bytes a key and 8 a reference
    private static final long SHARD_TABLE_LIMIT = 1L << 20;
    private static final int SLOT_BYTES = 16;
    private static final int CHUNKS_PER_REGION = 1 << (2 * REGION_SHIFT);
    // per shard: rebuild once the sections changed since the base (each counted once) reach the rebuild point, which
    // balances the rebuild's copy (the shard) against the folds' copies (the merged changes, every MAX_LAYERS publishes):
    // sqrt(8 x mean changes per publish x shard), kept between MIN_CHANGES_BEFORE_REBUILD and a quarter of the shard
    public static final int MIN_CHANGES_BEFORE_REBUILD = 64;
    public static final int MAX_LAYERS = 4;
    private static final int REBUILD_BALANCE = 8;
    private static final int MOST_CHANGED_SHARE_SHIFT = 2;
    // the mean changes per publish follows about this many publishes
    private static final int MEAN_WINDOW = 8;
    private static final Set<String> LOGGED = ConcurrentHashMap.newKeySet();

    private final Long2ObjectOpenHashMap<Long2ObjectOpenHashMap<ChunkNibbleArray>> shards = new Long2ObjectOpenHashMap<>();
    private final boolean strict;
    private int size;
    private boolean flat;
    private ShardedSnapshot published;
    // entries publishes have copied, for tests
    private long copiedEntries;

    /**
     * A map for a world whose sections run from bottomSection to topSection (exclusive); light keeps one more below
     * and above. Starts flat when a full shard of that height would need a table over 1 MB.
     */
    public ShardedNibbleMap(int bottomSection, int topSection, boolean strict) {
        super(0);
        this.strict = strict;
        long tallest = (long) CHUNKS_PER_REGION * lightSectionsTall(bottomSection, topSection);
        if (shardTableBytes(tallest) > SHARD_TABLE_LIMIT) {
            flat = true;
            MiddleEarth.LOGGER.logInfoMsg("[light] a world " + lightSectionsTall(bottomSection, topSection)
                    + " light sections tall keeps its light in one table: a region's would pass 1 MB");
        }
    }

    /** Installs a sharded map in a new, empty light storage; left as it is when the world's height isn't known. */
    public static void install(ChunkToNibbleArrayMap<?> storage, ChunkProvider provider) {
        if (!ENABLED || !(storage instanceof ChunkToNibbleArrayMapAccessor map)) return;
        Long2ObjectOpenHashMap<ChunkNibbleArray> arrays = map.middleearth$getArrays();
        if (arrays.getClass() != Long2ObjectOpenHashMap.class || !arrays.isEmpty()) return;
        BlockView world = provider.getWorld();
        if (world == null) return;
        map.middleearth$setArrays(new ShardedNibbleMap(world.getBottomSectionCoord(), world.getTopSectionCoord(), STRICT));
    }

    /** Section Ys a light map holds for these world bounds: one below the bottom and one above the top. */
    public static int lightSectionsTall(int bottomSection, int topSection) {
        return topSection - bottomSection + 2;
    }

    /** The table bytes a shard of this many sections needs, as fastutil sizes tables (load factor 0.75). */
    public static long shardTableBytes(long sections) {
        long slots = Long.highestOneBit(Math.max(2, (long) Math.ceil(sections / 0.75)) * 2 - 1);
        return slots * SLOT_BYTES;
    }

    /** The region a section key belongs to: its chunk x and z, each shifted down by 4 (flooring negatives). */
    public static long regionKey(long section) {
        int x = ChunkSectionPos.unpackX(section) >> REGION_SHIFT, z = ChunkSectionPos.unpackZ(section) >> REGION_SHIFT;
        return (long) x << 32 | (z & 0xFFFFFFFFL);
    }

    public boolean isFlat() {
        return flat;
    }

    /** Regions holding sections; for tests. */
    public int shardCount() {
        return shards.size();
    }

    @Override
    public ChunkNibbleArray get(long pos) {
        if (flat) return super.get(pos);
        Long2ObjectOpenHashMap<ChunkNibbleArray> shard = shards.get(regionKey(pos));
        return shard == null ? null : shard.get(pos);
    }

    @Override
    public ChunkNibbleArray getOrDefault(long pos, ChunkNibbleArray fallback) {
        if (flat) return super.getOrDefault(pos, fallback);
        Long2ObjectOpenHashMap<ChunkNibbleArray> shard = shards.get(regionKey(pos));
        return shard == null ? fallback : shard.getOrDefault(pos, fallback);
    }

    @Override
    public boolean containsKey(long pos) {
        if (flat) return super.containsKey(pos);
        Long2ObjectOpenHashMap<ChunkNibbleArray> shard = shards.get(regionKey(pos));
        return shard != null && shard.containsKey(pos);
    }

    @Override
    public ChunkNibbleArray put(long pos, ChunkNibbleArray array) {
        if (flat) return super.put(pos, array);
        long region = regionKey(pos);
        Long2ObjectOpenHashMap<ChunkNibbleArray> shard = shards.get(region);
        if (shard == null) {
            shard = new Long2ObjectOpenHashMap<>();
            shards.put(region, shard);
        }
        if (!shard.containsKey(pos)) size++;
        return shard.put(pos, array);
    }

    @Override
    public ChunkNibbleArray remove(long pos) {
        if (flat) return super.remove(pos);
        long region = regionKey(pos);
        Long2ObjectOpenHashMap<ChunkNibbleArray> shard = shards.get(region);
        if (shard == null || !shard.containsKey(pos)) return null;
        size--;
        ChunkNibbleArray old = shard.remove(pos);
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
    public ChunkNibbleArray defaultReturnValue() {
        return super.defaultReturnValue();
    }

    // a copy is a plain map, in either form; publishes never copy the live map, so each copy is counted
    @Override
    public Long2ObjectOpenHashMap<ChunkNibbleArray> clone() {
        LightStats.liveCloned();
        Long2ObjectOpenHashMap<ChunkNibbleArray> copy = new Long2ObjectOpenHashMap<>(size());
        if (flat) {
            for (ObjectIterator<Long2ObjectMap.Entry<ChunkNibbleArray>> it = super.long2ObjectEntrySet().fastIterator(); it.hasNext(); ) {
                Long2ObjectMap.Entry<ChunkNibbleArray> e = it.next();
                copy.put(e.getLongKey(), e.getValue());
            }
        } else {
            for (Long2ObjectOpenHashMap<ChunkNibbleArray> shard : shards.values()) copy.putAll(shard);
        }
        return copy;
    }

    /**
     * The next snapshot, given the sections changed since the last: the changed regions are layered or rebuilt, the
     * rest keep their published shard, and the directory is a new copy. Nothing already published is changed.
     */
    public ShardedSnapshot publish(LongSet changed) {
        ShardedSnapshot last = published;
        Long2ObjectOpenHashMap<LayeredLightMap> directory;
        long[] counts = new long[2];
        if (last == null) {
            directory = new Long2ObjectOpenHashMap<>(shards.size());
            for (Long2ObjectMap.Entry<Long2ObjectOpenHashMap<ChunkNibbleArray>> e : shards.long2ObjectEntrySet())
                directory.put(e.getLongKey(), next(null, e.getValue(), LongArrayList.of(), counts));
        } else {
            directory = last.shards.clone();
            for (Long2ObjectMap.Entry<LongArrayList> e : byRegion(changed).long2ObjectEntrySet()) {
                long region = e.getLongKey();
                Long2ObjectOpenHashMap<ChunkNibbleArray> shard = shards.get(region);
                if (shard == null) directory.remove(region);
                else directory.put(region, next(last.shards.get(region), shard, e.getValue(), counts));
            }
        }
        copiedEntries += counts[0];
        if (LightStats.ON) LightStats.publish((int) counts[0], (int) counts[1]);
        ShardedSnapshot snapshot = new ShardedSnapshot(directory, strict);
        published = snapshot;
        return snapshot;
    }

    private static Long2ObjectOpenHashMap<LongArrayList> byRegion(LongSet changed) {
        Long2ObjectOpenHashMap<LongArrayList> regions = new Long2ObjectOpenHashMap<>();
        for (LongIterator it = changed.iterator(); it.hasNext(); ) {
            long pos = it.nextLong();
            regions.computeIfAbsent(regionKey(pos), k -> new LongArrayList()).add(pos);
        }
        return regions;
    }

    /** The sections changed since the base at which a shard of this size is rebuilt, for this mean publish size. */
    public static int rebuildPoint(int shardSize, double meanChanges) {
        int most = Math.max(MIN_CHANGES_BEFORE_REBUILD, shardSize >> MOST_CHANGED_SHARE_SHIFT);
        double balanced = Math.sqrt(REBUILD_BALANCE * meanChanges * shardSize);
        return (int) Math.min(most, Math.max(MIN_CHANGES_BEFORE_REBUILD, balanced));
    }

    // one region's next published shard; counts[0] gets what it copied, counts[1] what one merged change map would have
    private static LayeredLightMap next(LayeredLightMap before, Long2ObjectOpenHashMap<ChunkNibbleArray> live, LongArrayList changed, long[] counts) {
        int n = changed.size();
        if (before == null) return rebuilt(live, n, counts, 0, 0);
        double mean = before.meanChanges + (n - before.meanChanges) / MEAN_WINDOW;
        int distinct = before.distinctChanges;
        for (int i = 0; i < n; i++) if (!before.changedSinceBase(changed.getLong(i))) distinct++;
        int limit = rebuildPoint(live.size(), mean);
        if (distinct > limit) return rebuilt(live, mean, counts, distinct, before.totalChanges + n);
        counts[1] += before.totalChanges + n;
        if (before.depth >= MAX_LAYERS) {
            // a long chain slows every lookup: fold it into one layer
            Long2ObjectOpenHashMap<ChunkNibbleArray> merged = before.mergedChanges();
            putChanged(live, changed, merged);
            counts[0] += merged.size();
            if (LightStats.ON) LightStats.regionPublish(LightStats.FOLD, n, limit);
            return new LayeredLightMap(before.base, merged, null, merged.size(), mean);
        }
        Long2ObjectOpenHashMap<ChunkNibbleArray> changes = new Long2ObjectOpenHashMap<>(n);
        putChanged(live, changed, changes);
        counts[0] += changes.size();
        if (LightStats.ON) LightStats.regionPublish(LightStats.LAYER, n, limit);
        return new LayeredLightMap(before.base, changes, before, distinct, mean);
    }

    private static LayeredLightMap rebuilt(Long2ObjectOpenHashMap<ChunkNibbleArray> live, double mean, long[] counts, int distinct, int total) {
        counts[0] += live.size();
        counts[1] += live.size();
        if (LightStats.ON) LightStats.rebuilt(live.size(), distinct, total);
        return new LayeredLightMap(live.clone(), new Long2ObjectOpenHashMap<>(), null, 0, mean);
    }

    /** Entries all publishes have copied; for tests. */
    public long copiedEntries() {
        return copiedEntries;
    }

    private static void putChanged(Long2ObjectOpenHashMap<ChunkNibbleArray> live, LongArrayList changed, Long2ObjectOpenHashMap<ChunkNibbleArray> into) {
        for (int i = 0; i < changed.size(); i++) {
            long pos = changed.getLong(i);
            ChunkNibbleArray array = live.get(pos);
            into.put(pos, array != null ? array : LayeredLightMap.REMOVED);
        }
    }

    // moves every section into the inherited table: from here on this is a plain map
    private void flatten(String method) {
        if (flat) return;
        if (strict) throw new IllegalStateException("ShardedNibbleMap." + method + " has no sharded form");
        if (LOGGED.add(method))
            MiddleEarth.LOGGER.logWarn("[light] a light map was asked for " + method + ", which it has no sharded form of: it runs as one table from now on");
        LightStats.flattened();
        flat = true;
        super.ensureCapacity(size);
        for (Long2ObjectOpenHashMap<ChunkNibbleArray> shard : shards.values())
            for (ObjectIterator<Long2ObjectMap.Entry<ChunkNibbleArray>> it = shard.long2ObjectEntrySet().fastIterator(); it.hasNext(); ) {
                Long2ObjectMap.Entry<ChunkNibbleArray> e = it.next();
                super.put(e.getLongKey(), e.getValue());
            }
        shards.clear();
        size = 0;
        published = null;
    }

    // every other public method: flatten, then the plain map's own

    @Override
    public <W> Function<Long, W> andThen(Function<? super ChunkNibbleArray, ? extends W> a0) {
        flatten("andThen");
        return super.andThen(a0);
    }

    @Override
    public Long2ByteFunction andThenByte(Object2ByteFunction<ChunkNibbleArray> a0) {
        flatten("andThenByte"); return super.andThenByte(a0);
    }

    @Override
    public Long2CharFunction andThenChar(Object2CharFunction<ChunkNibbleArray> a0) {
        flatten("andThenChar"); return super.andThenChar(a0);
    }

    @Override
    public Long2DoubleFunction andThenDouble(Object2DoubleFunction<ChunkNibbleArray> a0) {
        flatten("andThenDouble"); return super.andThenDouble(a0);
    }

    @Override
    public Long2FloatFunction andThenFloat(Object2FloatFunction<ChunkNibbleArray> a0) {
        flatten("andThenFloat"); return super.andThenFloat(a0);
    }

    @Override
    public Long2IntFunction andThenInt(Object2IntFunction<ChunkNibbleArray> a0) {
        flatten("andThenInt"); return super.andThenInt(a0);
    }

    @Override
    public Long2LongFunction andThenLong(Object2LongFunction<ChunkNibbleArray> a0) {
        flatten("andThenLong"); return super.andThenLong(a0);
    }

    @Override
    public <T> Long2ObjectFunction<T> andThenObject(Object2ObjectFunction<? super ChunkNibbleArray, ? extends T> a0) {
        flatten("andThenObject"); return super.andThenObject(a0);
    }

    @Override
    public <T> Long2ReferenceFunction<T> andThenReference(Object2ReferenceFunction<? super ChunkNibbleArray, ? extends T> a0) {
        flatten("andThenReference"); return super.andThenReference(a0);
    }

    @Override
    public Long2ShortFunction andThenShort(Object2ShortFunction<ChunkNibbleArray> a0) {
        flatten("andThenShort"); return super.andThenShort(a0);
    }

    @Override
    public ChunkNibbleArray apply(long a0) {
        flatten("apply"); return super.apply(a0);
    }

    @Override
    public ChunkNibbleArray apply(Long a0) {
        flatten("apply"); return super.apply(a0);
    }

    @Override
    public void clear() {
        flatten("clear"); super.clear();
    }

    @Override
    public <T> Function<T, ChunkNibbleArray> compose(Function<? super T, ? extends Long> a0) {
        flatten("compose"); return super.compose(a0);
    }

    @Override
    public Byte2ObjectFunction<ChunkNibbleArray> composeByte(Byte2LongFunction a0) {
        flatten("composeByte"); return super.composeByte(a0);
    }

    @Override
    public Char2ObjectFunction<ChunkNibbleArray> composeChar(Char2LongFunction a0) {
        flatten("composeChar"); return super.composeChar(a0);
    }

    @Override
    public Double2ObjectFunction<ChunkNibbleArray> composeDouble(Double2LongFunction a0) {
        flatten("composeDouble"); return super.composeDouble(a0);
    }

    @Override
    public Float2ObjectFunction<ChunkNibbleArray> composeFloat(Float2LongFunction a0) {
        flatten("composeFloat"); return super.composeFloat(a0);
    }

    @Override
    public Int2ObjectFunction<ChunkNibbleArray> composeInt(Int2LongFunction a0) {
        flatten("composeInt"); return super.composeInt(a0);
    }

    @Override
    public Long2ObjectFunction<ChunkNibbleArray> composeLong(Long2LongFunction a0) {
        flatten("composeLong"); return super.composeLong(a0);
    }

    @Override
    public <T> Object2ObjectFunction<T, ChunkNibbleArray> composeObject(Object2LongFunction<? super T> a0) {
        flatten("composeObject"); return super.composeObject(a0);
    }

    @Override
    public <T> Reference2ObjectFunction<T, ChunkNibbleArray> composeReference(Reference2LongFunction<? super T> a0) {
        flatten("composeReference"); return super.composeReference(a0);
    }

    @Override
    public Short2ObjectFunction<ChunkNibbleArray> composeShort(Short2LongFunction a0) {
        flatten("composeShort"); return super.composeShort(a0);
    }

    @Override
    public ChunkNibbleArray compute(long a0, BiFunction<? super Long, ? super ChunkNibbleArray, ? extends ChunkNibbleArray> a1) {
        flatten("compute"); return super.compute(a0, a1);
    }

    @Override
    public ChunkNibbleArray computeIfAbsent(long a0, Long2ObjectFunction<? extends ChunkNibbleArray> a1) {
        flatten("computeIfAbsent"); return super.computeIfAbsent(a0, a1);
    }

    @Override
    public ChunkNibbleArray computeIfAbsent(long a0, LongFunction<? extends ChunkNibbleArray> a1) {
        flatten("computeIfAbsent"); return super.computeIfAbsent(a0, a1);
    }

    @Override
    public ChunkNibbleArray computeIfAbsentPartial(long a0, Long2ObjectFunction<? extends ChunkNibbleArray> a1) {
        flatten("computeIfAbsentPartial"); return super.computeIfAbsentPartial(a0, a1);
    }

    @Override
    public ChunkNibbleArray computeIfPresent(long a0, BiFunction<? super Long, ? super ChunkNibbleArray, ? extends ChunkNibbleArray> a1) {
        flatten("computeIfPresent"); return super.computeIfPresent(a0, a1);
    }

    @Override
    public boolean containsKey(Object a0) {
        flatten("containsKey"); return super.containsKey(a0);
    }

    @Override
    public boolean containsValue(Object a0) {
        flatten("containsValue"); return super.containsValue(a0);
    }

    @Override
    public void defaultReturnValue(ChunkNibbleArray a0) {
        flatten("defaultReturnValue"); super.defaultReturnValue(a0);
    }

    @Override
    public void ensureCapacity(int a0) {
        flatten("ensureCapacity"); super.ensureCapacity(a0);
    }

    @Override
    public ObjectSet<Map.Entry<Long, ChunkNibbleArray>> entrySet() {
        flatten("entrySet"); return super.entrySet();
    }

    @Override
    public boolean equals(Object a0) {
        flatten("equals"); return super.equals(a0);
    }

    @Override
    public void forEach(LongObjectBiConsumer<? super ChunkNibbleArray> a0) {
        flatten("forEach"); super.forEach(a0);
    }

    @Override
    public void forEach(BiConsumer<? super Long, ? super ChunkNibbleArray> a0) {
        flatten("forEach"); super.forEach(a0);
    }

    @Override
    public ChunkNibbleArray get(Object a0) {
        flatten("get"); return super.get(a0);
    }

    @Override
    public ChunkNibbleArray getOrDefault(Object a0, ChunkNibbleArray a1) {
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
    public Long2ObjectMap.FastEntrySet<ChunkNibbleArray> long2ObjectEntrySet() {
        flatten("long2ObjectEntrySet"); return super.long2ObjectEntrySet();
    }

    @Override
    public ChunkNibbleArray merge(long a0, ChunkNibbleArray a1, BiFunction<? super ChunkNibbleArray, ? super ChunkNibbleArray, ? extends ChunkNibbleArray> a2) {
        flatten("merge"); return super.merge(a0, a1, a2);
    }

    @Override
    public ChunkNibbleArray put(Long a0, ChunkNibbleArray a1) {
        flatten("put"); return super.put(a0, a1);
    }

    @Override
    public void putAll(Map<? extends Long, ? extends ChunkNibbleArray> a0) {
        flatten("putAll"); super.putAll(a0);
    }

    @Override
    public ChunkNibbleArray putIfAbsent(long a0, ChunkNibbleArray a1) {
        flatten("putIfAbsent"); return super.putIfAbsent(a0, a1);
    }

    @Override
    public boolean remove(long a0, Object a1) {
        flatten("remove"); return super.remove(a0, a1);
    }

    @Override
    public ChunkNibbleArray remove(Object a0) {
        flatten("remove"); return super.remove(a0);
    }

    @Override
    public ChunkNibbleArray replace(long a0, ChunkNibbleArray a1) {
        flatten("replace"); return super.replace(a0, a1);
    }

    @Override
    public boolean replace(long a0, ChunkNibbleArray a1, ChunkNibbleArray a2) {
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
    public ObjectCollection<ChunkNibbleArray> values() {
        flatten("values"); return super.values();
    }

    @Override
    public ChunkNibbleArray putIfAbsent(Long a0, ChunkNibbleArray a1) {
        flatten("putIfAbsent"); return super.putIfAbsent(a0, a1);
    }

    @Override
    public boolean remove(Object a0, Object a1) {
        flatten("remove"); return super.remove(a0, a1);
    }

    @Override
    public boolean replace(Long a0, ChunkNibbleArray a1, ChunkNibbleArray a2) {
        flatten("replace"); return super.replace(a0, a1, a2);
    }

    @Override
    public ChunkNibbleArray replace(Long a0, ChunkNibbleArray a1) {
        flatten("replace"); return super.replace(a0, a1);
    }

    @Override
    public ChunkNibbleArray computeIfAbsent(Long a0, Function<? super Long, ? extends ChunkNibbleArray> a1) {
        flatten("computeIfAbsent"); return super.computeIfAbsent(a0, a1);
    }

    @Override
    public ChunkNibbleArray computeIfPresent(Long a0, BiFunction<? super Long, ? super ChunkNibbleArray, ? extends ChunkNibbleArray> a1) {
        flatten("computeIfPresent"); return super.computeIfPresent(a0, a1);
    }

    @Override
    public ChunkNibbleArray compute(Long a0, BiFunction<? super Long, ? super ChunkNibbleArray, ? extends ChunkNibbleArray> a1) {
        flatten("compute"); return super.compute(a0, a1);
    }

    @Override
    public ChunkNibbleArray merge(Long a0, ChunkNibbleArray a1, BiFunction<? super ChunkNibbleArray, ? super ChunkNibbleArray, ? extends ChunkNibbleArray> a2) {
        flatten("merge"); return super.merge(a0, a1, a2);
    }

    @Override
    public void replaceAll(BiFunction<? super Long, ? super ChunkNibbleArray, ? extends ChunkNibbleArray> a0) {
        flatten("replaceAll"); super.replaceAll(a0);
    }
}

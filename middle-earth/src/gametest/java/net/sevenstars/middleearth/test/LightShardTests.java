package net.sevenstars.middleearth.test;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongObjectBiConsumer;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.world.chunk.ChunkNibbleArray;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.perf.LayeredLightMap;
import net.sevenstars.middleearth.perf.LightShardGate;
import net.sevenstars.middleearth.perf.ShardedNibbleMap;
import net.sevenstars.middleearth.perf.ShardedSnapshot;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.LongFunction;

/**
 * Sharded light maps: region keys floor on negative chunks and every section Y the light range holds round-trips;
 * under random changes every snapshot reads exactly as a flat copy, clean regions keep their published shard and an
 * earlier snapshot never changes; every public method of the map types has an override; calls with no sharded form
 * throw in strict mode and flatten correctly otherwise; height decides between sharded and flat; no table passes
 * 1 MB. A lookup timing of flat against sharded is logged.
 */
public class LightShardTests {
    // this mod's worlds: sections -16 to 59, so light holds -17 to 60
    private static final int BOTTOM = -16, TOP = 60;
    private static final long TABLE_LIMIT = 1L << 20;

    private static ShardedNibbleMap map() {
        return new ShardedNibbleMap(BOTTOM, TOP, true);
    }

    @GameTest
    public void regionKeysFloorAndRoundTrip(TestContext context) {
        int[] chunks = {-17, -16, -15, -1, 0, 15, 16, 17};
        for (int x : chunks)
            for (int z : chunks) {
                long key = ShardedNibbleMap.regionKey(ChunkSectionPos.asLong(x, 0, z));
                context.assertTrue(key == ((long) Math.floorDiv(x, 16) << 32 | (Math.floorDiv(z, 16) & 0xFFFFFFFFL)),
                        "chunk " + x + "," + z + " is in the wrong region");
            }
        int[] extremes = {-(1 << 21), (1 << 21) - 1};
        int[] ys = {BOTTOM - 1, BOTTOM, 0, TOP - 1, TOP};
        ShardedNibbleMap live = map();
        Long2ObjectOpenHashMap<ChunkNibbleArray> reference = new Long2ObjectOpenHashMap<>();
        for (int x : concat(chunks, extremes))
            for (int z : concat(chunks, extremes))
                for (int y : ys) {
                    long pos = ChunkSectionPos.asLong(x, y, z);
                    context.assertTrue(ChunkSectionPos.unpackX(pos) == x && ChunkSectionPos.unpackY(pos) == y && ChunkSectionPos.unpackZ(pos) == z, "packing");
                    ChunkNibbleArray array = new ChunkNibbleArray();
                    live.put(pos, array);
                    reference.put(pos, array);
                }
        matches(context, live, reference, "after the puts");
        // region edges: the 16-chunk lines either side of zero split into separate shards
        context.assertTrue(ShardedNibbleMap.regionKey(ChunkSectionPos.asLong(-1, 0, 0)) != ShardedNibbleMap.regionKey(ChunkSectionPos.asLong(0, 0, 0)), "-1 and 0 share a region");
        context.assertTrue(ShardedNibbleMap.regionKey(ChunkSectionPos.asLong(-17, 0, 0)) != ShardedNibbleMap.regionKey(ChunkSectionPos.asLong(-16, 0, 0)), "-17 and -16 share a region");
        context.assertTrue(ShardedNibbleMap.regionKey(ChunkSectionPos.asLong(15, 0, 0)) != ShardedNibbleMap.regionKey(ChunkSectionPos.asLong(16, 0, 0)), "15 and 16 share a region");
        for (long pos : reference.keySet().toLongArray()) {
            context.assertTrue(live.remove(pos) == reference.remove(pos), "remove returned another array");
        }
        context.assertTrue(live.isEmpty() && live.shardCount() == 0, "removing everything left " + live.size() + " sections in " + live.shardCount() + " shards");
        context.complete();
    }

    private static int[] concat(int[] a, int[] b) {
        int[] out = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    private static void matches(TestContext context, Long2ObjectOpenHashMap<ChunkNibbleArray> map, Long2ObjectOpenHashMap<ChunkNibbleArray> reference, String when) {
        context.assertTrue(map.size() == reference.size(), when + ": " + map.size() + " sections, the reference has " + reference.size());
        for (Long2ObjectMap.Entry<ChunkNibbleArray> e : reference.long2ObjectEntrySet()) {
            if (map.get(e.getLongKey()) != e.getValue() || !map.containsKey(e.getLongKey()))
                throw new AssertionError(when + ": section " + e.getLongKey() + " reads another array");
        }
    }

    @GameTest(maxTicks = 400)
    public void snapshotsMatchAFlatCopyUnderChurn(TestContext context) {
        Random random = new Random(1234);
        ShardedNibbleMap live = map();
        Long2ObjectOpenHashMap<ChunkNibbleArray> reference = new Long2ObjectOpenHashMap<>();
        LongOpenHashSet changed = new LongOpenHashSet();
        ShardedSnapshot last = null;
        // an early snapshot and what it held, checked again at the end
        ShardedSnapshot kept = null;
        Long2ObjectOpenHashMap<ChunkNibbleArray> keptReference = null;
        LongArrayList touched = new LongArrayList();
        for (int publish = 0; publish < 200; publish++) {
            int ops = publish == 0 ? 4000 : random.nextInt(400);
            for (int i = 0; i < ops; i++) {
                long pos = ChunkSectionPos.asLong(random.nextInt(80) - 40, BOTTOM - 1 + random.nextInt(TOP - BOTTOM + 2), random.nextInt(80) - 40);
                if (random.nextInt(4) == 0) {
                    context.assertTrue(live.remove(pos) == reference.remove(pos), "remove differs");
                } else {
                    ChunkNibbleArray array = new ChunkNibbleArray();
                    live.put(pos, array);
                    reference.put(pos, array);
                }
                changed.add(pos);
                touched.add(pos);
            }
            LongOpenHashSet dirtyRegions = new LongOpenHashSet();
            for (long pos : changed) dirtyRegions.add(ShardedNibbleMap.regionKey(pos));
            ShardedSnapshot next = live.publish(changed);
            changed.clear();
            matches(context, live, reference, "live map at publish " + publish);
            for (long pos : touched) {
                if (next.get(pos) != reference.get(pos)) throw new AssertionError("publish " + publish + ": section " + pos + " reads another array");
            }
            touched.clear();
            matches(context, next.clone(), reference, "snapshot clone at publish " + publish);
            if (last != null) cleanShardsKept(context, last, next, dirtyRegions, publish);
            last = next;
            if (publish == 20) {
                kept = next;
                keptReference = reference.clone();
            }
        }
        // the live map went on changing for 179 publishes: the early snapshot still reads as it did
        matches(context, kept.clone(), keptReference, "the snapshot of publish 20, at the end");
        for (Long2ObjectMap.Entry<ChunkNibbleArray> e : keptReference.long2ObjectEntrySet())
            if (kept.get(e.getLongKey()) != e.getValue()) throw new AssertionError("the snapshot of publish 20 changed");
        context.complete();
    }

    // copy-on-write: a region no change touched keeps its published shard, a touched one gets a new one or goes
    private static void cleanShardsKept(TestContext context, ShardedSnapshot last, ShardedSnapshot next, LongOpenHashSet dirty, int publish) {
        for (int x = -3; x <= 2; x++)
            for (int z = -3; z <= 2; z++) {
                long region = (long) x << 32 | (z & 0xFFFFFFFFL);
                LayeredLightMap before = last.shard(region), after = next.shard(region);
                if (dirty.contains(region)) context.assertTrue(after == null || after != before, "publish " + publish + ": a changed region kept its shard");
                else context.assertTrue(after == before, "publish " + publish + ": an unchanged region got a new shard");
            }
    }

    @GameTest
    public void everyMapMethodIsOverridden(TestContext context) {
        List<String> missing = new ArrayList<>();
        for (Class<?> type : new Class<?>[]{ShardedNibbleMap.class, ShardedSnapshot.class})
            for (Method m : Long2ObjectOpenHashMap.class.getMethods()) {
                int mods = m.getModifiers();
                if (Modifier.isStatic(mods) || Modifier.isFinal(mods) || m.isBridge() || m.isSynthetic()) continue;
                try {
                    if (type.getMethod(m.getName(), m.getParameterTypes()).getDeclaringClass() != type)
                        missing.add(type.getSimpleName() + "." + m.getName() + Arrays.toString(m.getParameterTypes()));
                } catch (NoSuchMethodException e) {
                    throw new AssertionError(m + " is not on " + type, e);
                }
            }
        context.assertTrue(missing.isEmpty(), "not overridden: " + missing);
        context.complete();
    }

    // final methods can't be overridden and would read the empty inherited table: there must be none beyond Object's.
    // Protected members are reachable only from subclasses and fastutil's own package, never from vanilla's light code;
    // the known two are listed so a fastutil update that adds one is seen.
    @GameTest
    public void noFinalOrUnknownProtectedMethods(TestContext context) {
        List<String> finals = new ArrayList<>(), protecteds = new ArrayList<>();
        for (Method m : Long2ObjectOpenHashMap.class.getMethods())
            if (Modifier.isFinal(m.getModifiers()) && !Modifier.isStatic(m.getModifiers()) && m.getDeclaringClass() != Object.class) finals.add(m.toString());
        for (Class<?> c = Long2ObjectOpenHashMap.class; c != Object.class; c = c.getSuperclass())
            for (Method m : c.getDeclaredMethods())
                if (Modifier.isProtected(m.getModifiers())) protecteds.add(m.getName() + Arrays.toString(m.getParameterTypes()));
        context.assertTrue(finals.isEmpty(), "public final methods on the light map type: " + finals);
        context.assertTrue(protecteds.stream().sorted().toList().equals(List.of("rehash[int]", "shiftKeys[int]")),
                "protected methods changed: " + protecteds);
        context.complete();
    }

    // all eight cases: on only with no light-engine mod, the chunk system ours and the flag on
    @GameTest
    public void gateTurnsShardsOffForLightMods(TestContext context) {
        for (int bits = 0; bits < 8; bits++) {
            boolean lightMod = (bits & 1) != 0, chunkSystem = (bits & 2) != 0, flag = (bits & 4) != 0;
            boolean want = flag && !lightMod && !chunkSystem;
            context.assertTrue(LightShardGate.on(lightMod, chunkSystem, flag) == want,
                    "light mod " + lightMod + ", chunk system replaced " + chunkSystem + ", flag " + flag + ": should be " + (want ? "on" : "off"));
        }
        context.complete();
    }

    @GameTest
    public void strictThrowsAndReleaseFlattens(TestContext context) {
        ShardedNibbleMap strict = map();
        strict.put(1L, new ChunkNibbleArray());
        boolean threw = false;
        try {
            strict.keySet();
        } catch (IllegalStateException e) {
            threw = true;
        }
        context.assertTrue(threw, "strict mode let keySet through");
        ShardedSnapshot snapshot = strict.publish(LongOpenHashSet.of(1L));
        threw = false;
        try {
            snapshot.values();
        } catch (IllegalStateException e) {
            threw = true;
        }
        context.assertTrue(threw, "strict mode let a snapshot iterate");
        threw = false;
        try {
            snapshot.put(2L, new ChunkNibbleArray());
        } catch (UnsupportedOperationException e) {
            threw = true;
        }
        context.assertTrue(threw, "a snapshot took a write");
        Map<String, Consumer<Long2ObjectOpenHashMap<ChunkNibbleArray>>> calls = new HashMap<>();
        ChunkNibbleArray extra = new ChunkNibbleArray();
        long newKey = ChunkSectionPos.asLong(-33, 5, 70);
        calls.put("forEach", m -> m.forEach((BiConsumer<Long, ChunkNibbleArray>) (k, v) -> { }));
        calls.put("long2ObjectEntrySet", m -> m.long2ObjectEntrySet().size());
        calls.put("keySet", m -> m.keySet().size());
        calls.put("values", m -> m.values().size());
        calls.put("computeIfAbsent", m -> m.computeIfAbsent(newKey, (LongFunction<ChunkNibbleArray>) k -> extra));
        calls.put("merge", m -> m.merge(newKey, extra, (a, b) -> b));
        for (Map.Entry<String, Consumer<Long2ObjectOpenHashMap<ChunkNibbleArray>>> call : calls.entrySet()) {
            ShardedNibbleMap release = new ShardedNibbleMap(BOTTOM, TOP, false);
            Long2ObjectOpenHashMap<ChunkNibbleArray> reference = new Long2ObjectOpenHashMap<>();
            fill(release, reference, new Random(call.getKey().hashCode()));
            call.getValue().accept(release);
            call.getValue().accept(reference);
            context.assertTrue(release.isFlat(), call.getKey() + " did not flatten");
            matches(context, release, reference, "after " + call.getKey());
            int[] seen = new int[1];
            release.forEach((LongObjectBiConsumer<ChunkNibbleArray>) (k, v) -> {
                if (reference.get(k) != v) throw new AssertionError(call.getKey() + ": iteration gives another array");
                seen[0]++;
            });
            context.assertTrue(seen[0] == reference.size(), call.getKey() + ": iteration missed sections");
            ChunkNibbleArray after = new ChunkNibbleArray();
            release.put(7L, after);
            reference.put(7L, after);
            context.assertTrue(release.remove(newKey) == reference.remove(newKey), call.getKey() + ": remove after flattening differs");
            matches(context, release, reference, "writes after " + call.getKey());
        }
        context.complete();
    }

    private static void fill(ShardedNibbleMap map, Long2ObjectOpenHashMap<ChunkNibbleArray> reference, Random random) {
        for (int i = 0; i < 2000; i++) {
            long pos = ChunkSectionPos.asLong(random.nextInt(100) - 50, BOTTOM - 1 + random.nextInt(TOP - BOTTOM + 2), random.nextInt(100) - 50);
            ChunkNibbleArray array = new ChunkNibbleArray();
            map.put(pos, array);
            reference.put(pos, array);
        }
    }

    @GameTest
    public void heightDecidesShardingAndBoundsTables(TestContext context) {
        context.assertTrue(ShardedNibbleMap.lightSectionsTall(BOTTOM, TOP) == 78, "this mod's worlds hold 78 light sections");
        context.assertTrue(ShardedNibbleMap.lightSectionsTall(-4, 20) == 26, "a vanilla overworld holds 26");
        context.assertTrue(!new ShardedNibbleMap(-4, 20, true).isFlat(), "a vanilla-height world was not sharded");
        // a datapack world 4064 blocks tall: a full region's table would pass 1 MB, so it stays one table
        context.assertTrue(new ShardedNibbleMap(-127, 127, true).isFlat(), "a 4064-block world was sharded");
        // a vanilla-height world, its light range's own bottom and top
        ShardedNibbleMap vanilla = new ShardedNibbleMap(-4, 20, true);
        Long2ObjectOpenHashMap<ChunkNibbleArray> reference = new Long2ObjectOpenHashMap<>();
        for (int y : new int[]{-5, -4, 0, 19, 20}) {
            ChunkNibbleArray array = new ChunkNibbleArray();
            vanilla.put(ChunkSectionPos.asLong(-1, y, -1), array);
            reference.put(ChunkSectionPos.asLong(-1, y, -1), array);
        }
        matches(context, vanilla, reference, "vanilla-height bounds");
        // one region filled to this mod's full height, then 4096 regions of one section each
        ShardedNibbleMap full = map();
        ChunkNibbleArray shared = new ChunkNibbleArray();
        for (int x = 0; x < 16; x++)
            for (int z = 0; z < 16; z++)
                for (int y = BOTTOM - 1; y <= TOP; y++) full.put(ChunkSectionPos.asLong(x, y, z), shared);
        context.assertTrue(full.shardCount() == 1, "one region's sections spread over " + full.shardCount() + " shards");
        for (int x = 0; x < 64; x++)
            for (int z = 0; z < 64; z++) full.put(ChunkSectionPos.asLong(x * 16 + 100_000, 0, z * 16), shared);
        long largest = largestTable(full);
        ShardedSnapshot snapshot = full.publish(new LongOpenHashSet());
        largest = Math.max(largest, tableBytes(directory(snapshot)));
        context.assertTrue(largest <= TABLE_LIMIT, "a table of " + (largest >> 10) + " KB");
        context.complete();
    }

    private static long largestTable(ShardedNibbleMap map) {
        Long2ObjectOpenHashMap<?> shards = (Long2ObjectOpenHashMap<?>) field(ShardedNibbleMap.class, "shards", map);
        long largest = tableBytes(shards);
        for (Object shard : shards.values()) largest = Math.max(largest, tableBytes((Long2ObjectOpenHashMap<?>) shard));
        return largest;
    }

    private static Long2ObjectOpenHashMap<?> directory(ShardedSnapshot snapshot) {
        return (Long2ObjectOpenHashMap<?>) field(ShardedSnapshot.class, "shards", snapshot);
    }

    // the bigger of the key and value arrays, counting 8 bytes a slot for both
    private static long tableBytes(Long2ObjectOpenHashMap<?> map) {
        long[] keys = (long[]) field(Long2ObjectOpenHashMap.class, "key", map);
        return (long) keys.length * Long.BYTES;
    }

    private static Object field(Class<?> type, String name, Object of) {
        try {
            Field f = type.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(of);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("no field " + name, e);
        }
    }

    @GameTest(maxTicks = 400)
    public void lookupTimingIsLogged(TestContext context) {
        Random random = new Random(99);
        ShardedNibbleMap sharded = map();
        Long2ObjectOpenHashMap<ChunkNibbleArray> flat = new Long2ObjectOpenHashMap<>();
        ChunkNibbleArray shared = new ChunkNibbleArray();
        long[] keys = new long[1 << 20];
        for (int i = 0; i < keys.length; i++) {
            keys[i] = ChunkSectionPos.asLong(random.nextInt(600) - 300, BOTTOM - 1 + random.nextInt(TOP - BOTTOM + 2), random.nextInt(600) - 300);
            sharded.put(keys[i], shared);
            flat.put(keys[i], shared);
        }
        ShardedSnapshot snapshot = sharded.publish(new LongOpenHashSet());
        LayeredLightMap layered = new LayeredLightMap(flat, new Long2ObjectOpenHashMap<>(), null);
        long[] probes = new long[1 << 20];
        for (int i = 0; i < probes.length; i++) probes[i] = keys[random.nextInt(keys.length)];
        long flatNs = time(layered, probes), shardedNs = time(snapshot, probes);
        flatNs = Math.min(flatNs, time(layered, probes));
        shardedNs = Math.min(shardedNs, time(snapshot, probes));
        MiddleEarth.LOGGER.logInfoMsg("[light shards] " + sharded.shardCount() + " regions, " + keys.length + " sections: flat "
                + flatNs + " ns/get, sharded " + shardedNs + " ns/get");
        context.complete();
    }

    private static long time(Long2ObjectOpenHashMap<ChunkNibbleArray> map, long[] probes) {
        long found = 0, start = System.nanoTime();
        for (long p : probes) if (map.get(p) != null) found++;
        long ns = (System.nanoTime() - start) / probes.length;
        if (found == 0) throw new AssertionError("no lookups found anything");
        return ns;
    }
}

package net.sevenstars.middleearth.test;

import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.world.chunk.light.LightingProvider;
import net.minecraft.world.chunk.light.ChunkLightProvider;
import net.sevenstars.middleearth.mixin.perf.LightStorageAccessor;
import net.sevenstars.middleearth.mixin.perf.SkyLightDataColumnAccessor;
import net.sevenstars.middleearth.perf.ShardedColumnMap;
import net.sevenstars.middleearth.perf.ShardedColumnSnapshot;
import net.sevenstars.middleearth.perf.ShardedNibbleMap;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Sky light's sharded column map: under random changes every snapshot reads exactly as a flat copy, defaults
 * included, unchanged regions keep their published table and an earlier snapshot never changes; every public method
 * of the map type has an override; calls with no sharded form throw in strict mode and flatten correctly otherwise;
 * a new default needs no flattening and leaves earlier snapshots alone; vanilla's own Data.copy publishes a sharded snapshot, and loaded worlds use the sharded map.
 */
public class SkyColumnShardTests {
    private static final int DEFAULT = -17;
    private static final int ROUNDS = 200;

    private static long column(int x, int z) {
        return ChunkSectionPos.withZeroY(ChunkSectionPos.asLong(x, 0, z));
    }

    @GameTest(maxTicks = 400)
    public void columnSnapshotsMatchAFlatCopy(TestContext context) {
        Random random = new Random(41);
        ShardedColumnMap live = new ShardedColumnMap(DEFAULT, true);
        Long2IntOpenHashMap reference = new Long2IntOpenHashMap();
        reference.defaultReturnValue(DEFAULT);
        ShardedColumnSnapshot first = null, last = null;
        Long2IntOpenHashMap firstReference = null;
        for (int round = 0; round < ROUNDS; round++) {
            LongOpenHashSet dirty = new LongOpenHashSet();
            for (int i = 0, n = 1 + random.nextInt(40); i < n; i++) {
                long col = column(random.nextInt(96) - 48, random.nextInt(96) - 48);
                dirty.add(ShardedNibbleMap.regionKey(col));
                if (random.nextInt(4) == 0) context.assertTrue(live.remove(col) == reference.remove(col), "remove differs");
                else {
                    int top = random.nextInt(60) - 16;
                    context.assertTrue(live.put(col, top) == reference.put(col, top), "put differs");
                }
            }
            ShardedColumnSnapshot snapshot = live.publish();
            matches(context, snapshot, reference, "round " + round);
            matches(context, live, reference, "live, round " + round);
            if (last != null) unchangedKept(context, last, snapshot, dirty, round);
            if (first == null) {
                first = snapshot;
                firstReference = reference.clone();
            }
            last = snapshot;
        }
        matches(context, first, firstReference, "the first snapshot at the end");
        context.complete();
    }

    private static void matches(TestContext context, Long2IntOpenHashMap map, Long2IntOpenHashMap reference, String when) {
        context.assertTrue(map.size() == reference.size(), when + ": size " + map.size() + " against " + reference.size());
        context.assertTrue(map.defaultReturnValue() == reference.defaultReturnValue(), when + ": default differs");
        for (Long2IntMap.Entry e : reference.long2IntEntrySet())
            context.assertTrue(map.get(e.getLongKey()) == e.getIntValue() && map.containsKey(e.getLongKey()), when + ": column differs");
        for (int x = -60; x < 60; x += 7)
            for (int z = -60; z < 60; z += 5) {
                long col = column(x, z);
                context.assertTrue(map.get(col) == reference.get(col) && map.containsKey(col) == reference.containsKey(col), when + ": a probe differs");
            }
    }

    private static void unchangedKept(TestContext context, ShardedColumnSnapshot last, ShardedColumnSnapshot next, LongOpenHashSet dirty, int round) {
        for (int rx = -4; rx < 4; rx++)
            for (int rz = -4; rz < 4; rz++) {
                long region = (long) rx << 32 | (rz & 0xFFFFFFFFL);
                if (!dirty.contains(region))
                    context.assertTrue(last.shard(region) == next.shard(region), "round " + round + ": an unchanged region was copied");
            }
    }

    @GameTest
    public void everyColumnMapMethodIsOverridden(TestContext context) {
        List<String> missing = new ArrayList<>(), finals = new ArrayList<>(), protecteds = new ArrayList<>();
        for (Class<?> type : new Class<?>[]{ShardedColumnMap.class, ShardedColumnSnapshot.class})
            for (Method m : Long2IntOpenHashMap.class.getMethods()) {
                int mods = m.getModifiers();
                if (Modifier.isStatic(mods) || Modifier.isFinal(mods) || m.isBridge() || m.isSynthetic()) continue;
                try {
                    if (type.getMethod(m.getName(), m.getParameterTypes()).getDeclaringClass() != type)
                        missing.add(type.getSimpleName() + "." + m.getName() + Arrays.toString(m.getParameterTypes()));
                } catch (NoSuchMethodException e) {
                    throw new AssertionError(m + " is not on " + type, e);
                }
            }
        for (Method m : Long2IntOpenHashMap.class.getMethods())
            if (Modifier.isFinal(m.getModifiers()) && !Modifier.isStatic(m.getModifiers()) && m.getDeclaringClass() != Object.class)
                finals.add(m.getName() + Arrays.toString(m.getParameterTypes()));
        for (Class<?> c = Long2IntOpenHashMap.class; c != Object.class; c = c.getSuperclass())
            for (Method m : c.getDeclaredMethods())
                if (Modifier.isProtected(m.getModifiers())) protecteds.add(m.getName() + Arrays.toString(m.getParameterTypes()));
        context.assertTrue(missing.isEmpty(), "not overridden: " + missing);
        // the one final method only forwards to the overridable mergeInt
        context.assertTrue(finals.equals(List.of("mergeInt[long, int, interface it.unimi.dsi.fastutil.ints.IntBinaryOperator]")), "public final methods changed: " + finals);
        context.assertTrue(protecteds.stream().sorted().toList().equals(List.of("rehash[int]", "shiftKeys[int]")), "protected methods changed: " + protecteds);
        context.complete();
    }

    @GameTest
    public void columnStrictThrowsAndReleaseFlattens(TestContext context) {
        ShardedColumnMap strict = new ShardedColumnMap(DEFAULT, true);
        strict.put(column(1, 1), 5);
        context.assertTrue(throwsState(() -> strict.keySet()), "strict mode let keySet through");
        ShardedColumnSnapshot snapshot = strict.publish();
        context.assertTrue(throwsState(() -> snapshot.values()), "strict mode let a snapshot iterate");
        context.assertTrue(throwsUnsupported(() -> snapshot.put(column(2, 2), 3)), "a snapshot took a write");
        snapshot.defaultReturnValue(DEFAULT);
        context.assertTrue(throwsUnsupported(() -> snapshot.defaultReturnValue(DEFAULT + 1)), "a snapshot took a new default");

        ShardedColumnMap release = new ShardedColumnMap(DEFAULT, false);
        Long2IntOpenHashMap reference = new Long2IntOpenHashMap();
        reference.defaultReturnValue(DEFAULT);
        Random random = new Random(7);
        for (int i = 0; i < 500; i++) {
            long col = column(random.nextInt(80) - 40, random.nextInt(80) - 40);
            int top = random.nextInt(50);
            release.put(col, top);
            reference.put(col, top);
        }
        context.assertTrue(release.keySet().size() == reference.size(), "keySet after flattening differs");
        context.assertTrue(release.isFlat(), "keySet did not flatten");
        matches(context, release, reference, "after flattening");
        release.put(column(99, 99), 1);
        reference.put(column(99, 99), 1);
        context.assertTrue(release.remove(column(99, 99)) == reference.remove(column(99, 99)), "remove after flattening differs");
        matches(context, release, reference, "writes after flattening");
        context.complete();
    }

    // vanilla lowers the default whenever a lower section loads, on a map already holding columns
    @GameTest
    public void columnDefaultMovesWithoutFlattening(TestContext context) {
        ShardedColumnMap live = new ShardedColumnMap(DEFAULT, true);
        for (int x = -40; x < 40; x += 3) live.put(column(x, -x), x & 15);
        ShardedColumnSnapshot before = live.publish();
        live.defaultReturnValue(DEFAULT - 4);
        context.assertTrue(!live.isFlat(), "a new default flattened the map");
        context.assertTrue(live.get(column(1000, 1000)) == DEFAULT - 4, "a missing column did not read the new default");
        context.assertTrue(live.get(column(-40, 40)) == (-40 & 15), "a stored column changed with the default");
        context.assertTrue(before.get(column(1000, 1000)) == DEFAULT, "an earlier snapshot took the new default");
        ShardedColumnSnapshot after = live.publish();
        context.assertTrue(after.get(column(1000, 1000)) == DEFAULT - 4, "the next snapshot missed the new default");
        // a missing column in a region the new snapshot reuses unchanged from the earlier one
        context.assertTrue(after.get(column(-39, 40)) == DEFAULT - 4 && live.get(column(-39, 40)) == DEFAULT - 4,
                "a missing column in an unchanged region kept the old default");
        context.assertTrue(before.get(column(-39, 40)) == DEFAULT, "an earlier snapshot's unchanged region took the new default");
        context.complete();
    }

    @GameTest
    public void vanillaCopyPublishesASnapshot(TestContext context) throws ReflectiveOperationException {
        Class<?> data = Class.forName("net.minecraft.world.chunk.light.SkyLightStorage$Data");
        Constructor<?> make = data.getDeclaredConstructor(Long2ObjectOpenHashMap.class, Long2IntOpenHashMap.class, int.class);
        make.setAccessible(true);
        Method copy = data.getDeclaredMethod("copy");
        copy.setAccessible(true);
        ShardedColumnMap live = new ShardedColumnMap(DEFAULT, true);
        Long2IntOpenHashMap reference = new Long2IntOpenHashMap();
        reference.defaultReturnValue(DEFAULT);
        Object storage = make.newInstance(new Long2ObjectOpenHashMap<>(), live, DEFAULT);
        Random random = new Random(3);
        for (int round = 0; round < 20; round++) {
            for (int i = 0; i < 30; i++) {
                long col = column(random.nextInt(64) - 32, random.nextInt(64) - 32);
                int top = random.nextInt(40);
                live.put(col, top);
                reference.put(col, top);
            }
            Long2IntOpenHashMap published = ((SkyLightDataColumnAccessor) copy.invoke(storage)).middleearth$columns();
            context.assertTrue(published instanceof ShardedColumnSnapshot, "Data.copy did not publish a sharded snapshot");
            matches(context, published, reference, "Data.copy, round " + round);
        }

        LightingProvider provider = context.getWorld().getLightingProvider();
        Field sky = LightingProvider.class.getDeclaredField("skyLightProvider");
        sky.setAccessible(true);
        Field storageField = ChunkLightProvider.class.getDeclaredField("lightStorage");
        storageField.setAccessible(true);
        Object worldStorage = ((LightStorageAccessor) storageField.get(sky.get(provider))).middleearth$storage();
        context.assertTrue(((SkyLightDataColumnAccessor) worldStorage).middleearth$columns() instanceof ShardedColumnMap, "the world's sky light keeps a plain column map");
        context.complete();
    }

    private static boolean throwsState(Runnable call) {
        try {
            call.run();
            return false;
        } catch (IllegalStateException e) {
            return true;
        }
    }

    private static boolean throwsUnsupported(Runnable call) {
        try {
            call.run();
            return false;
        } catch (UnsupportedOperationException e) {
            return true;
        }
    }
}

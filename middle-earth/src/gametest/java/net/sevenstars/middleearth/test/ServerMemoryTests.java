package net.sevenstars.middleearth.test;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntArraySet;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Blocks;
import net.minecraft.server.world.ChunkHolder;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.collection.PackedIntegerArray;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.WorldChunk;
import net.minecraft.world.chunk.WrapperProtoChunk;
import net.minecraft.world.poi.PointOfInterestSet;
import net.minecraft.world.storage.SerializingRegionBasedStorage;
import net.minecraft.world.chunk.ChunkNibbleArray;
import net.minecraft.world.poi.PointOfInterestStorage;
import net.minecraft.world.poi.PointOfInterestTypes;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.mixin.perf.ServerChunkLoadingManagerAccessor;
import net.sevenstars.middleearth.perf.AutosavePacing;
import net.sevenstars.middleearth.perf.PrecompressedChunks;
import net.sevenstars.middleearth.perf.DistinctIndexFilter;
import net.sevenstars.middleearth.perf.DistinctValues;
import net.sevenstars.middleearth.perf.FeatureBiomeWalk;
import net.sevenstars.middleearth.perf.ReusedIterators;
import it.unimi.dsi.fastutil.objects.ObjectArraySet;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.PalettedContainer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedList;
import net.sevenstars.middleearth.features.generation.chunkgen.map.MiddleEarthHeightMap;
import java.util.List;
import net.sevenstars.middleearth.perf.LayeredLightMap;
import net.sevenstars.middleearth.perf.RegionStorageMemory;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Random;

/**
 * Server memory work: layered light snapshots read exactly as a flat copy would; the distinct-index walk gives the
 * indices, in the order, that vanilla's set gives; and points-of-interest sections leave memory only when empty and
 * saved, reloading on the next lookup.
 */
public class ServerMemoryTests {
    private static final int LIGHT_KEYS = 400;
    private static final int PUBLISHES = 60;
    private static final int MAX_LAYERS = 4;
    private static final int STORAGES = 500;
    private static final int BIOME_CHOICES = 12;
    private static final int FAR_BLOCKS = 4000;
    private static final int RESCAN_BLOCKS = 6000;

    @GameTest
    public void layeredLightMatchesFlatMap(TestContext context) {
        Random random = new Random(20261228L);
        ChunkNibbleArray[] arrays = new ChunkNibbleArray[8];
        for (int i = 0; i < arrays.length; i++) arrays[i] = new ChunkNibbleArray(i);
        Long2ObjectOpenHashMap<ChunkNibbleArray> live = new Long2ObjectOpenHashMap<>();
        for (long k = 0; k < LIGHT_KEYS / 2; k++) live.put(k, arrays[(int) (k % arrays.length)]);
        LayeredLightMap snapshot = new LayeredLightMap(live.clone(), new Long2ObjectOpenHashMap<>(), null);
        for (int publish = 0; publish < PUBLISHES; publish++) {
            Long2ObjectOpenHashMap<ChunkNibbleArray> changes = new Long2ObjectOpenHashMap<>();
            for (int n = random.nextInt(20); n > 0; n--) {
                long key = random.nextInt(LIGHT_KEYS);
                if (random.nextInt(4) == 0) {
                    live.remove(key);
                    changes.put(key, LayeredLightMap.REMOVED);
                } else {
                    ChunkNibbleArray a = arrays[random.nextInt(arrays.length)];
                    live.put(key, a);
                    changes.put(key, a);
                }
            }
            if (snapshot.depth >= MAX_LAYERS) {
                Long2ObjectOpenHashMap<ChunkNibbleArray> merged = snapshot.mergedChanges();
                merged.putAll(changes);
                snapshot = new LayeredLightMap(snapshot.base, merged, null);
            } else {
                snapshot = new LayeredLightMap(snapshot.base, changes, snapshot);
            }
            for (long key = 0; key < LIGHT_KEYS; key++) {
                context.assertTrue(snapshot.get(key) == live.get(key), "publish " + publish + " key " + key + " read wrong");
                context.assertTrue(snapshot.containsKey(key) == live.containsKey(key), "publish " + publish + " key " + key + " presence wrong");
            }
            context.assertTrue(snapshot.clone().equals(live), "publish " + publish + ": the flat copy differs");
            context.assertTrue(snapshot.depth <= MAX_LAYERS, "the chain grew past its limit");
        }
        context.complete();
    }

    @GameTest
    public void distinctIndicesMatchVanilla(TestContext context) {
        Random random = new Random(20261228L);
        for (int n = 0; n < STORAGES; n++) {
            int bits = 1 + random.nextInt(8);
            int size = random.nextBoolean() ? 4096 : 64;
            int range = 1 + random.nextInt((1 << bits) - 1 + 1);
            PackedIntegerArray storage = new PackedIntegerArray(bits, size);
            for (int i = 0; i < size; i++) storage.set(i, random.nextInt(range));
            IntArraySet vanilla = new IntArraySet();
            storage.forEach(vanilla::add);
            IntArraySet filtered = new IntArraySet();
            DistinctIndexFilter.forEachDistinct(storage, filtered::add, args -> {
                ((PackedIntegerArray) args[0]).forEach((java.util.function.IntConsumer) args[1]);
                return null;
            });
            context.assertTrue(new IntArrayList(vanilla).equals(new IntArrayList(filtered)),
                    "storage " + n + " (" + bits + " bits): indices or their order differ");
        }
        context.complete();
    }

    @GameTest
    public void distinctBiomesMatchVanilla(TestContext context) {
        ServerWorld world = context.getWorld();
        List<RegistryEntry<Biome>> biomes = world.getRegistryManager().getOrThrow(RegistryKeys.BIOME).streamEntries()
                .limit(BIOME_CHOICES).map(e -> (RegistryEntry<Biome>) e).toList();
        WorldChunk chunk = world.getWorldChunk(context.getAbsolutePos(BlockPos.ORIGIN));
        PalettedContainer<RegistryEntry<Biome>> base = chunk.getSectionArray()[0].getBiomeContainer().copy();
        Random random = new Random(20261228L);
        for (int n = 0; n < STORAGES; n++) {
            PalettedContainer<RegistryEntry<Biome>> container = base.copy();
            int kinds = 1 + random.nextInt(biomes.size());
            for (int i = 0; i < 64; i++)
                if (random.nextInt(3) > 0) container.swapUnsafe(i & 3, (i >> 2) & 3, i >> 4, biomes.get(random.nextInt(kinds)));
            ObjectArraySet<Object> vanilla = new ObjectArraySet<>();
            container.forEachValue(vanilla::add);
            ObjectArraySet<Object> walked = new ObjectArraySet<>();
            ((DistinctValues) container).middleearth$forEachDistinct(walked::add);
            context.assertTrue(new ArrayList<>(vanilla).equals(new ArrayList<>(walked)), "container " + n + ": biomes or their order differ");
        }
        // the whole walk against vanilla's, over the same stream of chunks
        ChunkPos center = chunk.getPos();
        ObjectArraySet<Object> vanilla = new ObjectArraySet<>();
        ChunkPos.stream(center, 1).forEach(pos -> {
            for (ChunkSection section : world.getChunk(pos.x, pos.z).getSectionArray()) section.getBiomeContainer().forEachValue(vanilla::add);
        });
        ObjectArraySet<Object> walked = new ObjectArraySet<>();
        FeatureBiomeWalk walker = FeatureBiomeWalk.start(world, walked);
        try {
            ChunkPos.stream(center, 1).forEach(walker);
        } finally {
            FeatureBiomeWalk.release(walker);
        }
        context.assertTrue(new ArrayList<>(vanilla).equals(new ArrayList<>(walked)), "the biome walk differs from vanilla's");
        context.complete();
    }

    @GameTest
    public void reusedIteratorsWalkAsTheList(TestContext context) {
        Random random = new Random(20261228L);
        for (int n = 0; n < STORAGES; n++) {
            List<Integer> outer = random.nextBoolean() ? new LinkedList<>() : new ArrayList<>();
            List<Integer> inner = new LinkedList<>();
            int outerSize = random.nextInt(40), innerSize = random.nextInt(6);
            for (int i = 0; i < outerSize; i++) outer.add(random.nextInt());
            for (int i = 0; i < innerSize; i++) inner.add(random.nextInt());
            List<Integer> expected = new ArrayList<>(), walked = new ArrayList<>();
            for (Integer a : outer) {
                expected.add(a);
                for (Integer b : inner) expected.add(b);
            }
            int scope = ReusedIterators.open();
            try {
                for (Iterator<Integer> a = ReusedIterators.over(outer); a.hasNext(); ) {
                    walked.add(a.next());
                    for (Iterator<Integer> b = ReusedIterators.over(inner); b.hasNext(); ) walked.add(b.next());
                    // a loop left early holds its iterator until the scope closes; the walks around it are unharmed
                    Iterator<Integer> abandoned = ReusedIterators.over(inner);
                    if (abandoned.hasNext()) abandoned.next();
                    // a re-entrant call opens its own scope inside this one
                    int inside = ReusedIterators.open();
                    try {
                        for (Iterator<Integer> c = ReusedIterators.over(inner); c.hasNext(); ) c.next();
                    } finally {
                        ReusedIterators.close(inside);
                    }
                }
            } finally {
                ReusedIterators.close(scope);
            }
            context.assertTrue(expected.equals(walked), "list " + n + ": a reused walk differs from the list's own");
        }
        context.complete();
    }

    @GameTest
    public void heldChunkHeightsSurviveRecycling(TestContext context) {
        // chunks 16 rows apart in z share a cache slot
        int x = 3100, z = 1400;
        float[] fresh = columns(MiddleEarthHeightMap.getChunkHeights(x, z));
        MiddleEarthHeightMap.ChunkHeights held = MiddleEarthHeightMap.holdChunkHeights(x, z);
        try {
            for (int k = 1; k <= 4; k++) {
                MiddleEarthHeightMap.ChunkHeights other = MiddleEarthHeightMap.getChunkHeights(x, z + 16 * k);
                context.assertTrue(other != held, "a held entry was recycled");
                context.assertTrue(Arrays.equals(columns(other), columns(MiddleEarthHeightMap.getChunkHeights(x, z + 16 * k))), "a recycled entry reads wrong");
            }
            context.assertTrue(Arrays.equals(fresh, columns(held)), "the held entry's heights changed under neighbour lookups");
        } finally {
            MiddleEarthHeightMap.releaseChunkHeights(held);
        }
        // released, the slot recycles: same values as computed from scratch
        MiddleEarthHeightMap.ChunkHeights a = MiddleEarthHeightMap.getChunkHeights(x, z + 16);
        float[] other = columns(a);
        MiddleEarthHeightMap.ChunkHeights b = MiddleEarthHeightMap.getChunkHeights(x, z + 32);
        context.assertTrue(a == b, "an evicted entry was not recycled");
        context.assertTrue(Arrays.equals(columns(MiddleEarthHeightMap.getChunkHeights(x, z)), fresh), "a recycled entry gives other heights");
        context.assertTrue(Arrays.equals(columns(MiddleEarthHeightMap.getChunkHeights(x, z + 16)), other), "a recycled entry gives other heights");
        context.complete();
    }

    private static float[] columns(MiddleEarthHeightMap.ChunkHeights heights) {
        float[] out = new float[256];
        for (int dz = 0; dz < 16; dz++)
            for (int dx = 0; dx < 16; dx++) out[dz * 16 + dx] = heights.at(dx, dz);
        return out;
    }

    @GameTest(maxTicks = 200)
    public void poiForgetsOnlyEmptySavedChunks(TestContext context) {
        ServerWorld world = context.getWorld();
        PointOfInterestStorage poi = world.getPointOfInterestStorage();
        if (!(poi instanceof RegionStorageMemory memory)) {
            context.complete(); // stands down beside Lithium or a chunk-system mod
            return;
        }
        // a chunk far from everything, read but never changed: saved as far as the storage knows
        BlockPos far = context.getAbsolutePos(new BlockPos(FAR_BLOCKS, 0, FAR_BLOCKS));
        long farChunk = new ChunkPos(far).toLong();
        context.assertFalse(poi.hasTypeAt(PointOfInterestTypes.MEETING, far), "a point of interest where none was placed");
        context.assertTrue(memory.middleearth$forget(farChunk) == RegionStorageMemory.Forget.FORGOTTEN, "an empty saved chunk stayed");
        context.assertTrue(memory.middleearth$forget(farChunk) == RegionStorageMemory.Forget.NOT_LOADED, "forgotten twice");
        context.assertFalse(poi.hasTypeAt(PointOfInterestTypes.MEETING, far), "a lookup after forgetting failed");
        context.assertTrue(memory.middleearth$forget(farChunk) == RegionStorageMemory.Forget.FORGOTTEN, "the lookup did not load it back");

        // a chunk holding a point of interest is never dropped, saved or not
        BlockPos bell = context.getAbsolutePos(new BlockPos(1, 1, 1));
        context.setBlockState(new BlockPos(1, 1, 1), Blocks.BELL);
        long bellChunk = new ChunkPos(bell).toLong();
        context.assertTrue(poi.hasTypeAt(PointOfInterestTypes.MEETING, bell), "the bell is not a point of interest");
        RegionStorageMemory.Forget unsaved = memory.middleearth$forget(bellChunk);
        context.assertTrue(unsaved == RegionStorageMemory.Forget.UNSAVED || unsaved == RegionStorageMemory.Forget.IN_USE,
                "a chunk with a new point of interest was " + unsaved);
        poi.saveChunk(new ChunkPos(bell));
        context.assertTrue(memory.middleearth$forget(bellChunk) == RegionStorageMemory.Forget.IN_USE, "a saved chunk with a bell was let go");
        context.assertTrue(poi.hasTypeAt(PointOfInterestTypes.MEETING, bell), "the bell was lost");
        context.complete();
    }

    // vanilla rescans a section whose set is marked invalid when its chunk loads; a forgotten one must come back from
    // disk still invalid and be rescanned the same way
    @GameTest(maxTicks = 200)
    public void poiRescansForgottenInvalidSection(TestContext context) throws ReflectiveOperationException {
        ServerWorld world = context.getWorld();
        PointOfInterestStorage poi = world.getPointOfInterestStorage();
        if (!(poi instanceof RegionStorageMemory memory)) {
            context.complete();
            return;
        }
        BlockPos bell = context.getAbsolutePos(new BlockPos(RESCAN_BLOCKS, 0, RESCAN_BLOCKS)).withY(world.getBottomY() + 8);
        WorldChunk chunk = world.getWorldChunk(bell);
        ChunkSection section = chunk.getSection(chunk.getSectionIndex(bell.getY()));
        // written straight into the section, so the storage never hears of it
        section.setBlockState(bell.getX() & 15, bell.getY() & 15, bell.getZ() & 15, Blocks.BELL.getDefaultState());
        long sectionKey = ChunkSectionPos.from(bell).asLong();
        Method getOrCreate = SerializingRegionBasedStorage.class.getDeclaredMethod("getOrCreate", long.class);
        getOrCreate.setAccessible(true);
        PointOfInterestSet set = (PointOfInterestSet) getOrCreate.invoke(poi, sectionKey);
        Field valid = PointOfInterestSet.class.getDeclaredField("valid");
        valid.setAccessible(true);
        valid.setBoolean(set, false);
        ChunkPos chunkPos = chunk.getPos();
        poi.saveChunk(chunkPos);
        context.assertTrue(memory.middleearth$forget(chunkPos.toLong()) == RegionStorageMemory.Forget.FORGOTTEN, "an empty saved chunk stayed");
        context.assertFalse(poi.hasTypeAt(PointOfInterestTypes.MEETING, bell), "found before any rescan");
        poi.initForPalette(ChunkSectionPos.from(bell), section);
        context.assertTrue(poi.hasTypeAt(PointOfInterestTypes.MEETING, bell), "the reloaded invalid section was not rescanned");
        context.complete();
    }

    // Freshly generated chunks stay unsaved until an autosave or unload writes them, and the test server writes in
    // sync, so both autosave tests run in batches of their own: they save the test world once, wait until it is
    // written, and only then check their own chunk, with a walk too short to reach the in-flight cap.
    // The test server ticks as fast as it can, so the waits are bounded by wall time and the tick limit is only a backstop.
    private static final long DRAIN_NANOS = 120_000_000_000L;
    private static final int BACKSTOP_TICKS = 100_000_000;
    // vanilla's per-tick saver starts saves only below this many in flight
    private static final int TICK_SAVER_LIMIT = 128;
    // at most this many unsaved chunks the autosave can write, so a walk starting under TICK_SAVER_LIMIT stays below
    // the 256 cap; chunks still generating around the area are skipped by every save walk and written on unload
    private static final int QUIET_UNSAVED = 64;
    // the in-flight cap the autosave defers at (maxSavesInFlight); a setup walk over twice this many must reach it
    private static final int SAVES_IN_FLIGHT_CAP = 256;

    // the autosave defers only while the server runs and the disk is behind; with the disk keeping up it saves as before
    @GameTest(maxTicks = BACKSTOP_TICKS, environment = "middle-earth-test:autosave_keeping_up")
    public void autosaveLeavesToTickSaverOnlyWhenBehind(TestContext context) {
        context.assertTrue(AutosavePacing.leaveToTickSaver(true, true), "a running server with the disk behind did not defer");
        context.assertFalse(AutosavePacing.leaveToTickSaver(true, false), "a disk keeping up deferred the autosave");
        context.assertFalse(AutosavePacing.leaveToTickSaver(false, true), "saves on stop were deferred");
        context.assertFalse(AutosavePacing.leaveToTickSaver(false, true, true), "the autosave deferred with pacing switched off");
        ServerWorld world = context.getWorld();
        long[] deadline = new long[1];
        context.createTimedTaskRunner()
                .createAndAddReported(() -> deadline[0] = saveTestWorld(context, world))
                .createAndAdd(() -> awaitOrDeadline(context, savesDrained(world), deadline[0]))
                .createAndAddReported(() -> context.assertTrue(savesDrained(world), "the world's save backlog never drained " + backlog(world)))
                .createAndAddReported(() -> {
                    WorldChunk chunk = dirtyChunk(context, world);
                    long before = AutosavePacing.leftSoFar();
                    world.getChunkManager().save(false);
                    context.assertFalse(chunk.needsSaving(), "an autosave with the disk keeping up left a dirty chunk unsaved");
                    context.assertTrue(AutosavePacing.leftSoFar() == before, "an autosave with the disk keeping up deferred a chunk");
                })
                .completeIfSuccessful();
    }

    // with the disk behind, the autosave leaves a dirty chunk dirty and queued, and the per-tick saver writes it afterwards
    @GameTest(maxTicks = BACKSTOP_TICKS, environment = "middle-earth-test:autosave_deferred")
    public void deferredAutosaveChunkIsStillWritten(TestContext context) {
        ServerWorld world = context.getWorld();
        WorldChunk[] chunk = new WorldChunk[1];
        long[] deadline = new long[1];
        context.createTimedTaskRunner()
                .createAndAddReported(() -> deadline[0] = saveTestWorld(context, world))
                .createAndAdd(() -> awaitOrDeadline(context, savesDrained(world), deadline[0]))
                .createAndAddReported(() -> context.assertTrue(savesDrained(world), "the world's save backlog never drained " + backlog(world)))
                .createAndAddReported(() -> {
                    chunk[0] = dirtyChunk(context, world);
                    long before = AutosavePacing.leftSoFar();
                    AutosavePacing.forceDiskBehind(true);
                    try {
                        world.getChunkManager().save(false);
                    } finally {
                        AutosavePacing.forceDiskBehind(false);
                    }
                    context.assertTrue(chunk[0].needsSaving(), "a deferred autosave wrote the chunk anyway");
                    context.assertTrue(AutosavePacing.leftSoFar() > before, "the deferred chunk was not counted");
                    context.assertTrue(saver(world).middleearth$getChunksToSave().contains(chunk[0].getPos().toLong()),
                            "the deferred chunk was not queued for the per-tick saver");
                    deadline[0] = System.nanoTime() + DRAIN_NANOS;
                })
                // vanilla's per-tick saver: up to 20 a tick, each chunk at most every 10 s, so pass as soon as it writes
                .createAndAdd(() -> awaitOrDeadline(context, !chunk[0].needsSaving(), deadline[0]))
                .createAndAddReported(() -> context.assertFalse(chunk[0].needsSaving(), "the per-tick saver never wrote the deferred chunk " + backlog(world)))
                .completeIfSuccessful();
    }

    private static WorldChunk dirtyChunk(TestContext context, ServerWorld world) {
        context.setBlockState(new BlockPos(1, 1, 1), Blocks.STONE);
        WorldChunk chunk = world.getWorldChunk(context.getAbsolutePos(new BlockPos(1, 1, 1)));
        context.assertTrue(chunk.needsSaving(), "the changed chunk was not marked for saving");
        return chunk;
    }

    private static boolean savesDrained(ServerWorld world) {
        return saver(world).middleearth$getChunksBeingSavedCount().get() < TICK_SAVER_LIMIT && !PrecompressedChunks.overBudget()
                && unsavedChunks(world) <= QUIET_UNSAVED;
    }

    // saves the test world once; a world big enough to reach the cap must leave some chunks to the per-tick saver,
    // so the wait that follows proves that saver wrote them
    private static long saveTestWorld(TestContext context, ServerWorld world) {
        int writable = unsavedChunks(world);
        long before = AutosavePacing.leftSoFar();
        world.getChunkManager().save(false);
        if (writable > 2 * SAVES_IN_FLIGHT_CAP) {
            context.assertTrue(AutosavePacing.leftSoFar() > before, "an autosave over " + writable + " unsaved chunks deferred none");
        } else {
            MiddleEarth.LOGGER.logInfoMsg("[autosave test] the test world had " + writable + " unsaved chunks, too few to reach the in-flight cap");
        }
        return System.nanoTime() + DRAIN_NANOS;
    }

    // a retried step: passes once the condition holds, or once the wall-time deadline is past so the next step reports it
    private static void awaitOrDeadline(TestContext context, boolean done, long deadline) {
        context.assertTrue(done || System.nanoTime() > deadline, "waiting");
    }

    // the chunks vanilla's ServerChunkLoadingManager.save(ChunkHolder, long) can write, less its 10 s per-chunk cooldown
    private static int unsavedChunks(ServerWorld world) {
        int unsaved = 0;
        for (ChunkHolder holder : saver(world).middleearth$getChunkHolders().values()) {
            if (!holder.isAccessible() || !holder.isSavable()) continue;
            Chunk latest = holder.getLatest();
            if ((latest instanceof WrapperProtoChunk || latest instanceof WorldChunk) && latest.needsSaving()) unsaved++;
        }
        return unsaved;
    }

    private static String backlog(ServerWorld world) {
        ServerChunkLoadingManagerAccessor saver = saver(world);
        return "[in flight " + saver.middleearth$getChunksBeingSavedCount().get() + ", queued " + saver.middleearth$getChunksToSave().size()
                + ", unsaved and saveable " + unsavedChunks(world) + " of " + saver.middleearth$getChunkHolders().size() + " holders]";
    }

    private static ServerChunkLoadingManagerAccessor saver(ServerWorld world) {
        return (ServerChunkLoadingManagerAccessor) world.getChunkManager().chunkLoadingManager;
    }
}

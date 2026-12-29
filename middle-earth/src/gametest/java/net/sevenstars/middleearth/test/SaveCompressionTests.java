package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.SerializedChunk;
import net.minecraft.world.storage.ChunkCompressionFormat;
import net.sevenstars.middleearth.features.generation.map.MapRegionStore;
import net.sevenstars.middleearth.perf.DirectZlib;
import net.sevenstars.middleearth.perf.SectionNbt;
import com.mojang.serialization.Codec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtOps;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.PalettedContainer;
import net.minecraft.world.chunk.PalettesFactory;
import net.minecraft.world.chunk.ReadableContainer;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Chunk compression outside the collector's JNI lock writes exactly what vanilla's DEFLATE stream writes and reads
 * back with vanilla's reader; the strip bake of map regions writes the same files the whole-image bake did; and the
 * region baker survives running out of memory.
 */
public class SaveCompressionTests {
    private static final int SYNTHETIC = 300;
    private static final int SECTION_BLOCKS = 4096;
    private static final int SECTION_BIOMES = 64;
    private static final int CHUNK_RADIUS = 3;
    private static final long RETRY_WAIT_NANOS = 15_000_000_000L;

    @GameTest
    public void directSectionNbtMatchesCodec(TestContext context) throws IOException {
        ServerWorld world = context.getWorld();
        PalettesFactory factory = PalettesFactory.fromRegistryManager(world.getRegistryManager());
        List<BlockState> states = new ArrayList<>();
        Block.STATE_IDS.forEach(states::add);
        List<RegistryEntry<Biome>> biomes = new ArrayList<>();
        world.getRegistryManager().getOrThrow(RegistryKeys.BIOME).streamEntries().forEach(biomes::add);
        List<PalettedContainer<BlockState>> blockContainers = new ArrayList<>();
        List<PalettedContainer<RegistryEntry<Biome>>> biomeContainers = new ArrayList<>();
        for (ChunkSection section : world.getChunk(context.getAbsolutePos(BlockPos.ORIGIN)).getSectionArray()) {
            blockContainers.add(section.getBlockStateContainer());
            biomeContainers.add(section.getBiomeContainer().copy());
        }
        // fresh containers: the single-value palette with nothing packed, block and biome
        blockContainers.add(factory.getBlockStateContainer());
        biomeContainers.add(factory.getBiomeContainer());
        // every palette kind: one value, linear, hash map and the global palette
        Random random = new Random(20261228L);
        int[] kinds = {1, 2, 5, 16, 17, 120, 300, 4096};
        for (int n = 0; n < SYNTHETIC; n++) {
            int k = kinds[n % kinds.length];
            List<BlockState> pick = new ArrayList<>();
            for (int i = 0; i < k; i++) pick.add(states.get(random.nextInt(states.size())));
            PalettedContainer<BlockState> blocks = factory.getBlockStateContainer();
            for (int i = 0; i < SECTION_BLOCKS; i++) blocks.swapUnsafe(i & 15, i >> 8, (i >> 4) & 15, pick.get(random.nextInt(k)));
            blockContainers.add(blocks);
            int b = 1 + random.nextInt(Math.min(biomes.size(), SECTION_BIOMES));
            PalettedContainer<RegistryEntry<Biome>> biomeContainer = factory.getBiomeContainer();
            for (int i = 0; i < SECTION_BIOMES; i++) biomeContainer.swapUnsafe(i & 3, i >> 4, (i >> 2) & 3, biomes.get(random.nextInt(b)));
            biomeContainers.add(biomeContainer);
        }
        for (int i = 0; i < blockContainers.size(); i++)
            sameAsCodec(context, factory.blockStatesContainerCodec(), factory, blockContainers.get(i), 16, "block container " + i);
        for (int i = 0; i < biomeContainers.size(); i++)
            sameAsCodec(context, factory.biomeContainerCodec(), factory, biomeContainers.get(i), 4, "biome container " + i);
        context.complete();
    }

    // the direct compound writes the codec's bytes, and the codec reads it back to the same values
    private static <T, C extends ReadableContainer<T>> void sameAsCodec(TestContext context, Codec<C> codec, PalettesFactory factory, C container,
                                                                       int edge, String what) throws IOException {
        NbtElement vanilla = codec.encodeStart(NbtOps.INSTANCE, container).getOrThrow();
        NbtElement direct = SectionNbt.encode(factory, codec, container);
        context.assertTrue(direct != null, what + ": not written directly");
        context.assertTrue(Arrays.equals(bytesOf(vanilla), bytesOf(direct)), what + ": the direct bytes differ from the codec's");
        C read = codec.parse(NbtOps.INSTANCE, direct).getOrThrow();
        for (int y = 0; y < edge; y++)
            for (int z = 0; z < edge; z++)
                for (int x = 0; x < edge; x++)
                    context.assertTrue(read.get(x, y, z).equals(container.get(x, y, z)), what + ": read back differs at " + x + "," + y + "," + z);
    }

    private static byte[] bytesOf(NbtElement element) throws IOException {
        NbtCompound wrapper = new NbtCompound();
        wrapper.put("x", element);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        NbtIo.write(wrapper, new DataOutputStream(out));
        return out.toByteArray();
    }

    @GameTest(maxTicks = 100)
    public void directDeflateMatchesVanilla(TestContext context) {
        List<NbtCompound> samples = new ArrayList<>();
        ServerWorld world = context.getWorld();
        BlockPos origin = context.getAbsolutePos(BlockPos.ORIGIN);
        int cx = origin.getX() >> 4, cz = origin.getZ() >> 4;
        for (int dx = -CHUNK_RADIUS; dx <= CHUNK_RADIUS; dx++)
            for (int dz = -CHUNK_RADIUS; dz <= CHUNK_RADIUS; dz++) {
                Chunk chunk = world.getChunkManager().getChunk(cx + dx, cz + dz, ChunkStatus.FULL, false);
                if (chunk != null) samples.add(SerializedChunk.fromChunk(world, chunk).serialize());
            }
        context.assertTrue(!samples.isEmpty(), "no loaded chunk to serialise");
        Random random = new Random(20261227L);
        for (int i = 0; i < SYNTHETIC; i++) samples.add(synthetic(random, i));
        try {
            for (int i = 0; i < samples.size(); i++) compare(context, samples.get(i), i);
        } catch (IOException e) {
            throw new AssertionError("compression failed", e);
        }
        context.complete();
    }

    // sizes from empty to several megabytes, as noise and as long runs, so inputs cross the direct buffers' slices
    private static NbtCompound synthetic(Random random, int i) {
        NbtCompound nbt = new NbtCompound();
        int size = i % 30 == 0 ? random.nextInt(6 << 20) : random.nextInt(200_000);
        byte[] bytes = new byte[size];
        if (i % 2 == 0) random.nextBytes(bytes);
        else for (int b = 0; b < size; b++) bytes[b] = (byte) ((b / (1 + i % 97)) & 0x7);
        nbt.putByteArray("data", bytes);
        nbt.putLongArray("states", random.longs(random.nextInt(4096)).toArray());
        NbtList list = new NbtList();
        for (int e = random.nextInt(64); e > 0; e--) {
            NbtCompound entry = new NbtCompound();
            entry.putString("id", "minecraft:block_" + random.nextInt(1000));
            entry.putInt("x", random.nextInt());
            list.add(entry);
        }
        nbt.put("entries", list);
        return nbt;
    }

    private static void compare(TestContext context, NbtCompound nbt, int i) throws IOException {
        ChunkCompressionFormat format = ChunkCompressionFormat.DEFLATE;
        ByteArrayOutputStream vanilla = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(format.wrap(vanilla))) {
            NbtIo.writeCompound(nbt, out);
        }
        byte[] expected = vanilla.toByteArray();
        byte[] ours = DirectZlib.deflateChunk(nbt, format.getId());
        int length = (ours[0] & 0xFF) << 24 | (ours[1] & 0xFF) << 16 | (ours[2] & 0xFF) << 8 | ours[3] & 0xFF;
        context.assertEquals(expected.length + 1, length, "sample " + i + ": length field");
        context.assertEquals((int) format.getId(), (int) ours[4], "sample " + i + ": format id");
        context.assertTrue(Arrays.equals(expected, 0, expected.length, ours, 5, ours.length), "sample " + i + ": bytes differ from vanilla's");
        // read back by vanilla's reader, and by ours
        NbtCompound back;
        try (InputStream in = format.wrap(new ByteArrayInputStream(ours, 5, ours.length - 5)); DataInputStream data = new DataInputStream(in)) {
            back = NbtIo.readCompound(data, NbtSizeTracker.ofUnlimitedBytes());
        }
        context.assertTrue(nbt.equals(back), "sample " + i + ": vanilla's reader gives different NBT");
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        NbtIo.writeCompound(nbt, new DataOutputStream(raw));
        context.assertTrue(Arrays.equals(raw.toByteArray(), DirectZlib.inflate(ours, 5, ours.length - 5)), "sample " + i + ": our reader gives different bytes");
    }

    @GameTest(maxTicks = 20)
    public void compressesAfterRelease(TestContext context) {
        // a server stop ends every thread's deflater; the next save on the same thread must start afresh
        NbtCompound nbt = synthetic(new Random(7), 1);
        try {
            byte[] before = DirectZlib.deflateChunk(nbt, ChunkCompressionFormat.DEFLATE.getId());
            DirectZlib.releaseAll();
            byte[] after = DirectZlib.deflateChunk(nbt, ChunkCompressionFormat.DEFLATE.getId());
            context.assertTrue(Arrays.equals(before, after), "bytes differ after the release");
            DirectZlib.releaseAll();
            context.assertTrue(Arrays.equals(DirectZlib.inflate(after, 5, after.length - 5), DirectZlib.inflate(before, 5, before.length - 5)),
                    "inflating after the release differs");
        } catch (IOException e) {
            throw new AssertionError("compression after release failed", e);
        }
        context.complete();
    }

    @GameTest(maxTicks = 100)
    public void stripBakeMatchesEarlierBakes(TestContext context) {
        // stores the whole-image bake wrote, still current for their images, baked again in strips
        int compared = 0;
        try {
            Path dir = Files.createTempDirectory("me-region-bake");
            for (int rx = 0; rx < 32 && compared < 2; rx++)
                for (int rz = 0; rz < 32 && compared < 2; rz++) {
                    Path earlier = MapRegionStore.regionFile(rx, rz);
                    if (!Files.exists(earlier)) continue;
                    Path fresh = dir.resolve(rx + "_" + rz + ".bin");
                    MapRegionStore.writeStore(fresh, MapRegionStore.biomePath(rx, rz), MapRegionStore.heightPath(rx, rz));
                    context.assertEquals(-1L, Files.mismatch(earlier, fresh), "region " + rx + "_" + rz + ": strip bake differs");
                    Files.delete(fresh);
                    compared++;
                }
            Files.delete(dir);
        } catch (IOException e) {
            throw new AssertionError("region bake failed", e);
        }
        context.assertTrue(compared > 0, "no earlier region bake to compare against");
        context.complete();
    }

    // an idle test server ticks thousands of times a second, so the wait for the 5 s retry is timed by the clock
    @GameTest(maxTicks = 2_000_000)
    public void bakerSurvivesOutOfMemory(TestContext context) {
        long key = 0L; // region 0_0
        AtomicInteger calls = new AtomicInteger();
        MapRegionStore.bakeHook = k -> {
            if (k == key && calls.incrementAndGet() == 1) throw new OutOfMemoryError("simulated by the test");
        };
        context.assertEquals(5_000L, MapRegionStore.retryDelayMs(1), "first retry");
        context.assertEquals(30_000L, MapRegionStore.retryDelayMs(2), "second retry");
        context.assertEquals(-1L, MapRegionStore.retryDelayMs(3), "then it bakes on first use");
        MapRegionStore.bakeAheadNow(0, 0);
        awaitRetry(context, calls, System.nanoTime() + RETRY_WAIT_NANOS);
    }

    private static void awaitRetry(TestContext context, AtomicInteger calls, long deadline) {
        context.waitAndRun(20, () -> {
            if (calls.get() >= 2 || System.nanoTime() > deadline) {
                MapRegionStore.bakeHook = null;
                context.assertTrue(calls.get() >= 2, "the region wasn't tried again after running out of memory");
                boolean alive = Thread.getAllStackTraces().keySet().stream().anyMatch(t -> t.getName().equals("ME region baker") && t.isAlive());
                context.assertTrue(alive, "the region baker thread died");
                context.complete();
            } else awaitRetry(context, calls, deadline);
        });
    }
}

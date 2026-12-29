package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.ProtoChunk;
import net.minecraft.world.chunk.SerializedChunk;
import net.minecraft.world.chunk.UpgradeData;
import net.minecraft.world.chunk.WorldChunk;
import net.minecraft.world.chunk.WrapperProtoChunk;
import net.minecraft.world.tick.SimpleTickScheduler;
import net.sevenstars.middleearth.perf.LazySections;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Lazy proto-chunk sections: a fresh proto fills its column on first read with sections equal to vanilla's empty ones,
 * saves exactly as an eagerly filled proto does, fills once when many threads read it together, and protos given
 * their sections (as loaded ones are), wrappers and full chunks are never lazy.
 */
public class LazyProtoSectionsTests {
    private static final ChunkPos FAR = new ChunkPos(1_000_000 >> 4, 1_000_000 >> 4);
    private static final int READERS = 8;
    private static final int BIOME_CELLS = 4;

    private static ProtoChunk fresh(ServerWorld world) {
        return new ProtoChunk(FAR, UpgradeData.NO_UPGRADE_DATA, world, world.getPalettesFactory(), null);
    }

    // given its own (empty) array, as a chunk loaded from disk is: vanilla fills it at construction
    private static ProtoChunk eager(ServerWorld world) {
        return new ProtoChunk(FAR, UpgradeData.NO_UPGRADE_DATA, new ChunkSection[world.countVerticalSections()],
                new SimpleTickScheduler<>(), new SimpleTickScheduler<>(), world, world.getPalettesFactory(), null);
    }

    @GameTest
    public void freshProtoFillsLikeVanilla(TestContext context) {
        ServerWorld world = context.getWorld();
        ProtoChunk lazy = fresh(world), filled = eager(world);
        context.assertTrue(!LazySections.ENABLED || LazySections.pending(lazy), "a fresh proto was filled at construction");
        context.assertFalse(LazySections.pending(filled), "a proto given its sections is lazy");
        // vanilla refuses biome reads before the biomes step
        lazy.setStatus(ChunkStatus.BIOMES);
        filled.setStatus(ChunkStatus.BIOMES);
        int y = world.getBottomY() + 5;
        context.assertTrue(lazy.getBiomeForNoiseGen(0, y >> 2, 0).equals(filled.getBiomeForNoiseGen(0, y >> 2, 0)),
                "the first biome read differs from vanilla's");
        context.assertFalse(LazySections.pending(lazy), "a biome read left the proto unfilled");
        ChunkSection[] a = lazy.getSectionArray(), b = filled.getSectionArray();
        context.assertTrue(a.length == b.length, "section counts differ");
        for (int i = 0; i < a.length; i++) {
            context.assertTrue(a[i] != null && a[i].isEmpty() && a[i].getBlockStateContainer().getElementBits() == 0,
                    "section " + i + " isn't vanilla's empty section");
            for (int x = 0; x < BIOME_CELLS; x++)
                for (int yy = 0; yy < BIOME_CELLS; yy++)
                    for (int z = 0; z < BIOME_CELLS; z++)
                        context.assertTrue(a[i].getBiome(x, yy, z).equals(b[i].getBiome(x, yy, z)), "section " + i + " biome differs");
        }
        context.complete();
    }

    @GameTest
    public void lazyProtoSavesLikeAFilledOne(TestContext context) {
        ServerWorld world = context.getWorld();
        NbtCompound lazy = SerializedChunk.fromChunk(world, fresh(world)).serialize();
        NbtCompound filled = SerializedChunk.fromChunk(world, eager(world)).serialize();
        context.assertTrue(lazy.equals(filled), "a lazy proto saves differently from a filled one");
        context.complete();
    }

    @GameTest
    public void concurrentReadersSeeOneFilledColumn(TestContext context) throws InterruptedException {
        ProtoChunk lazy = fresh(context.getWorld());
        ExecutorService pool = Executors.newFixedThreadPool(READERS);
        CountDownLatch start = new CountDownLatch(1), done = new CountDownLatch(READERS);
        ConcurrentHashMap<Integer, ChunkSection> seen = new ConcurrentHashMap<>();
        AtomicBoolean partial = new AtomicBoolean();
        try {
            for (int t = 0; t < READERS; t++) {
                pool.execute(() -> {
                    try {
                        start.await();
                        ChunkSection[] sections = lazy.getSectionArray();
                        for (int i = 0; i < sections.length; i++) {
                            if (sections[i] == null || sections[i].getBiomeContainer() == null) partial.set(true);
                            else if (seen.putIfAbsent(i, sections[i]) instanceof ChunkSection other && other != sections[i]) partial.set(true);
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        done.countDown();
                    }
                });
            }
            start.countDown();
            context.assertTrue(done.await(10, TimeUnit.SECONDS), "the readers didn't finish");
        } finally {
            pool.shutdownNow();
        }
        context.assertFalse(partial.get(), "a reader saw an unfilled section or a second column");
        context.complete();
    }

    @GameTest
    public void wrappersAndFullChunksAreNeverLazy(TestContext context) {
        ServerWorld world = context.getWorld();
        WorldChunk chunk = world.getWorldChunk(context.getAbsolutePos(BlockPos.ORIGIN));
        context.assertFalse(LazySections.pending(chunk), "a full chunk is lazy");
        context.assertFalse(LazySections.pending(new WrapperProtoChunk(chunk, true)), "a wrapper is lazy");
        context.complete();
    }
}

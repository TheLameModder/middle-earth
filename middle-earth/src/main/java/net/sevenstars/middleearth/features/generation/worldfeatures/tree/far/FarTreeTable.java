package net.sevenstars.middleearth.features.generation.worldfeatures.tree.far;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.WorldSavePath;
import net.minecraft.world.dimension.DimensionType;
import net.sevenstars.middleearth.perf.coldsave.ColdPack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * The far tree summaries of every generated chunk, kept beside the world in one small file per region
 * (<dimension>/middle-earth/far_trees/r.x.z.bin) and never inside the chunks, so a saved chunk reloads exactly as before.
 * Worldgen workers record into memory; one disk thread loads and writes the files. A region's file is dropped when the
 * region itself is gone (trimmed or regenerated), so it never outlives the chunks it describes. Memory is bounded: clean
 * regions nobody asked for lately are let go.
 */
public final class FarTreeTable {
    private static final Logger LOG = LoggerFactory.getLogger("FarTreeTable");
    private static final int MAGIC = 0x4D454654, VERSION = 1;   // "MEFT"
    private static final String EXTENSION = ".bin";
    private static final int MAX_REGIONS = 256;
    private static final long IDLE_MS = 60_000;
    private static final ExecutorService DISK = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ME far tree table");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.setUncaughtExceptionHandler((th, e) -> LOG.error("Far tree table thread failed", e));
        return t;
    });

    private static volatile FarTreeTable current;

    private final Path dir, regionDir;
    // a file written by this run is never taken for one whose region was trimmed: its chunks may not be saved yet
    private final long startedAt = System.currentTimeMillis();
    private final Map<Long, Region> regions = new ConcurrentHashMap<>();

    private FarTreeTable(Path dimension) {
        this.dir = dimension.resolve("middle-earth").resolve("far_trees");
        this.regionDir = dimension.resolve("region");
    }

    /** the table of Middle-earth's world, made on first use */
    public static FarTreeTable of(ServerWorld world) {
        FarTreeTable t = current;
        if (t != null) return t;
        synchronized (FarTreeTable.class) {
            if (current == null) current = new FarTreeTable(DimensionType.getSaveDirectory(world.getRegistryKey(), world.getServer().getSavePath(WorldSavePath.ROOT)));
            return current;
        }
    }

    /** writes every changed region and lets the table go; called as the server stops */
    static void close() {
        FarTreeTable t;
        synchronized (FarTreeTable.class) {
            t = current;
            current = null;
        }
        if (t == null) return;
        try {
            DISK.submit(t::flushAll).get(30, TimeUnit.SECONDS);
        } catch (Exception e) {
            LOG.warn("Far tree table not fully written at stop", e);
        }
    }

    static FarTreeTable currentOrNull() {
        return current;
    }

    // recording

    void record(int chunkX, int chunkZ, FarTreeSummary summary) {
        long key = regionKey(chunkX >> 5, chunkZ >> 5);
        while (!add(regions.computeIfAbsent(key, Region::new), chunkX, chunkZ, summary)) {
            // the region was let go between the lookup and the lock: take the new one
        }
        FarTreePush.fresh(chunkX, chunkZ);
    }

    private static boolean add(Region r, int chunkX, int chunkZ, FarTreeSummary summary) {
        synchronized (r) {
            if (r.evicted) return false;
            List<FarTreeSummary> trees = r.chunks.computeIfAbsent(chunkKey(chunkX, chunkZ), k -> new ArrayList<>(4));
            // the same tree generated again (a chunk made over) replaces itself
            trees.removeIf(t -> t.localX() == summary.localX() && t.localZ() == summary.localZ() && t.baseY() == summary.baseY());
            trees.add(summary);
            r.dirty = true;
            r.touched = System.currentTimeMillis();
            return true;
        }
    }

    // reading

    /** a chunk's trees, an empty array where it holds none, or null while its region is still being read from disk */
    FarTreeSummary[] chunk(int chunkX, int chunkZ) {
        Region r = regions.computeIfAbsent(regionKey(chunkX >> 5, chunkZ >> 5), Region::new);
        synchronized (r) {
            r.touched = System.currentTimeMillis();
            if (!r.loaded) {
                if (!r.loading) {
                    r.loading = true;
                    DISK.execute(() -> load(r));
                }
                return null;
            }
            List<FarTreeSummary> trees = r.chunks.get(chunkKey(chunkX, chunkZ));
            return trees == null ? EMPTY : trees.toArray(EMPTY);
        }
    }

    private static final FarTreeSummary[] EMPTY = new FarTreeSummary[0];

    /** a chunk's summaries as the network and disk carry them, in bytes */
    static int encodedSize(FarTreeSummary[] trees) {
        ByteBuf buf = Unpooled.buffer();
        writeChunk(buf, 0, trees);
        return buf.readableBytes();
    }

    static void writeChunk(ByteBuf buf, int index, FarTreeSummary[] trees) {
        buf.writeShort(index);
        FarTreeSummary.writeVarInt(buf, trees.length);
        for (FarTreeSummary t : trees) t.write(buf);
    }

    // disk thread

    void tick(long now) {
        DISK.execute(() -> {
            for (Region r : regions.values()) save(r);
            if (regions.size() <= MAX_REGIONS) return;
            regions.values().removeIf(r -> {
                synchronized (r) {
                    r.evicted = !r.dirty && now - r.touched > IDLE_MS;
                    return r.evicted;
                }
            });
        });
    }

    private void flushAll() {
        for (Region r : regions.values()) save(r);
    }

    /** test hook: reads a region now, on the calling thread */
    void loadNow(int chunkX, int chunkZ) {
        load(regions.computeIfAbsent(regionKey(chunkX >> 5, chunkZ >> 5), Region::new));
    }

    /** test hook: writes every changed region now and forgets them all, so the next read comes from disk */
    void flushAndForget() {
        flushAll();
        regions.clear();
    }

    private void load(Region r) {
        Path file = file(r);
        Long2ObjectOpenHashMap<List<FarTreeSummary>> disk = new Long2ObjectOpenHashMap<>();
        try {
            if (Files.exists(file)) {
                if (!regionExists(r) && Files.getLastModifiedTime(file).toMillis() < startedAt) {
                    Files.delete(file);
                    LOG.info("Deleted far tree file {}: its region file is gone and it was written before this run", file);
                }
                else disk = decode(r, Files.readAllBytes(file));
            }
        } catch (IOException | DataFormatException | RuntimeException e) {
            LOG.warn("Unreadable far tree file {}, starting it again", file, e);
        }
        synchronized (r) {
            // what worldgen recorded since this region was first asked for is newer than the file
            for (var e : disk.long2ObjectEntrySet()) r.chunks.putIfAbsent(e.getLongKey(), e.getValue());
            r.loaded = true;
            r.loading = false;
        }
    }

    private void save(Region r) {
        byte[] bytes;
        synchronized (r) {
            if (!r.dirty) return;
            if (!r.loaded) {
                // merge with the file first, or writing would drop what it held
                r.loading = true;
            } else {
                bytes = encode(r);
                r.dirty = false;
                write(r, bytes);
                return;
            }
        }
        load(r);
        synchronized (r) {
            bytes = encode(r);
            r.dirty = false;
        }
        write(r, bytes);
    }

    private void write(Region r, byte[] bytes) {
        Path file = file(r), tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            Files.createDirectories(dir);
            Files.write(tmp, bytes);
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            LOG.warn("Could not write far tree file {}", file, e);
            synchronized (r) {
                r.dirty = true;
            }
        }
    }

    // a region whose chunks are gone (trimmed or made again) loses its trees too
    private boolean regionExists(Region r) {
        String name = "r." + r.x + "." + r.z;
        return Files.exists(regionDir.resolve(name + ".mca")) || Files.exists(regionDir.resolve(name + ColdPack.EXTENSION));
    }

    private Path file(Region r) {
        return dir.resolve("r." + r.x + "." + r.z + EXTENSION);
    }

    // called holding r
    private static byte[] encode(Region r) {
        ByteBuf buf = Unpooled.buffer();
        buf.writeInt(MAGIC);
        buf.writeByte(VERSION);
        FarTreeSummary.writeVarInt(buf, r.chunks.size());
        for (var e : r.chunks.long2ObjectEntrySet()) {
            int cx = (int) (e.getLongKey() >> 32), cz = (int) e.getLongKey();
            writeChunk(buf, (cx & 31) << 5 | (cz & 31), e.getValue().toArray(EMPTY));
        }
        byte[] raw = new byte[buf.readableBytes()];
        buf.readBytes(raw);
        Deflater deflater = new Deflater(Deflater.BEST_COMPRESSION);
        try {
            deflater.setInput(raw);
            deflater.finish();
            ByteArrayOutputStream out = new ByteArrayOutputStream(raw.length / 2 + 16);
            byte[] chunk = new byte[4096];
            while (!deflater.finished()) out.write(chunk, 0, deflater.deflate(chunk));
            return out.toByteArray();
        } finally {
            deflater.end();
        }
    }

    private static Long2ObjectOpenHashMap<List<FarTreeSummary>> decode(Region r, byte[] packed) throws DataFormatException {
        Inflater inflater = new Inflater();
        ByteArrayOutputStream out = new ByteArrayOutputStream(packed.length * 3);
        try {
            inflater.setInput(packed);
            byte[] chunk = new byte[4096];
            while (!inflater.finished()) {
                int n = inflater.inflate(chunk);
                if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) throw new DataFormatException("truncated");
                out.write(chunk, 0, n);
            }
        } finally {
            inflater.end();
        }
        ByteBuf buf = Unpooled.wrappedBuffer(out.toByteArray());
        if (buf.readInt() != MAGIC || buf.readUnsignedByte() != VERSION) throw new DataFormatException("not a far tree file");
        Long2ObjectOpenHashMap<List<FarTreeSummary>> chunks = new Long2ObjectOpenHashMap<>();
        int count = FarTreeSummary.readVarInt(buf);
        for (int i = 0; i < count; i++) {
            int index = buf.readUnsignedShort(), n = FarTreeSummary.readVarInt(buf);
            List<FarTreeSummary> trees = new ArrayList<>(n);
            for (int j = 0; j < n; j++) trees.add(FarTreeSummary.read(buf));
            chunks.put(chunkKey((r.x << 5) + (index >> 5), (r.z << 5) + (index & 31)), trees);
        }
        return chunks;
    }

    static long chunkKey(int chunkX, int chunkZ) {
        return (long) chunkX << 32 | (chunkZ & 0xFFFFFFFFL);
    }

    private static long regionKey(int regionX, int regionZ) {
        return (long) regionX << 32 | (regionZ & 0xFFFFFFFFL);
    }

    private static final class Region {
        final int x, z;
        final Long2ObjectOpenHashMap<List<FarTreeSummary>> chunks = new Long2ObjectOpenHashMap<>();
        boolean loaded, loading, dirty, evicted;
        long touched = System.currentTimeMillis();

        Region(long key) {
            this.x = (int) (key >> 32);
            this.z = (int) key;
        }
    }
}

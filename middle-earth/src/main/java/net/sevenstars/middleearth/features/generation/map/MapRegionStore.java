package net.sevenstars.middleearth.features.generation.map;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.sevenstars.middleearth.features.generation.biomes.surface.MapBasedBiomePool;
import net.sevenstars.middleearth.features.generation.biomes.surface.MapBasedCustomBiome;
import net.sevenstars.middleearth.utils.resources.FileUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadLocalRandom;

/**
 * A map region's biome and height images baked once into a file under <map data>/regioncache and read through a memory
 * mapping, as the relief is: the region costs almost no heap where the two decoded images cost ~64 MB. The file name
 * carries the PNGs' sizes and dates, so a rebaked map makes new files. Lookups return exactly what the images gave:
 * the biome image's colours as a palette plus a 1- or 2-byte index per pixel, the height image's getRGB value as 3
 * bytes (4 when it has transparency).
 *
 * Layout (little endian): int MAGIC, int VERSION, int width, int height, int palette size (0: no biome image), int
 * index bytes, int height bytes per pixel (0: no height image), int[palette] ARGB, then the indices, then the heights.
 * Images are streamed from the PNG a strip of rows at a time (StripPngReader), so a bake holds under 1 MB of pixels; a
 * PNG in another form is decoded whole instead, which gives the same store.
 */
public final class MapRegionStore {
    private static final Logger LOGGER = LoggerFactory.getLogger("middle-earth/map");
    private static final int MAGIC = 0x4D455247, VERSION = 1, HEADER = 7 * 4;
    private static final int HEIGHT_BYTES_OFFSET = 6 * 4;
    // 3000 x 64 ARGB values: 768 KB, under G1's humongous size
    private static final int STRIP_ROWS = 64;
    // a streamed bake holds under 1 MB, but one decoded whole holds both images (~64 MB): at most two bakes at once keeps
    // the first visit to new land off the heap's edge even then
    private static final Semaphore BAKES = new Semaphore(2);
    // regions already logged as decoded whole, so each is logged once
    private static final java.util.Set<String> DECODED_WHOLE = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** How a bake reads the images: streamed in strips, or decoded whole as before (the fallback, and tests' reference). */
    public enum Decode { STREAMED, WHOLE }

    final int width, height;
    private final MappedByteBuffer data;
    private final MapBasedCustomBiome[] biomes;
    private final int indexBytes, indexStart, heightBytes, heightStart;

    private MapRegionStore(MappedByteBuffer data) {
        this.data = data;
        if (data.getInt(0) != MAGIC || data.getInt(4) != VERSION) throw new IllegalStateException("not a region store");
        width = data.getInt(8);
        height = data.getInt(12);
        int palette = data.getInt(16);
        indexBytes = data.getInt(20);
        heightBytes = data.getInt(24);
        biomes = palette == 0 ? null : new MapBasedCustomBiome[palette];
        for (int i = 0; i < palette; i++) {
            int argb = data.getInt(HEADER + i * 4);
            MapBasedCustomBiome b;
            try {
                b = MapBasedBiomePool.getBiomeByColor(argb);
            } catch (RuntimeException e) {
                b = MapBasedBiomePool.defaultBiome;
            }
            biomes[i] = b;
        }
        indexStart = HEADER + palette * 4;
        heightStart = indexStart + (palette == 0 ? 0 : width * height * indexBytes);
        if (data.capacity() != (long) heightStart + (long) width * height * heightBytes)
            throw new IllegalStateException("region store is truncated or corrupt");
    }

    boolean hasBiomes() {
        return biomes != null;
    }

    boolean hasHeights() {
        return heightBytes != 0;
    }

    /** as MiddleEarthMapRegion.getBiome on the image: the default biome off the image (getRGB threw, the region caught it) */
    MapBasedCustomBiome biome(int x, int y) {
        if (x < 0 || y < 0 || x >= width || y >= height) return MapBasedBiomePool.defaultBiome;
        int i = y * width + x;
        int index = indexBytes == 1 ? data.get(indexStart + i) & 0xFF : data.getShort(indexStart + i * 2) & 0xFFFF;
        return biomes[index];
    }

    /** as BufferedImage.getRGB on the height image, which throws off the image */
    int heightRgb(int x, int y) {
        if (x < 0 || y < 0 || x >= width || y >= height) throw new ArrayIndexOutOfBoundsException("Coordinate out of bounds!");
        int i = heightStart + (y * width + x) * heightBytes;
        int rgb = (data.get(i) & 0xFF) << 16 | (data.get(i + 1) & 0xFF) << 8 | (data.get(i + 2) & 0xFF);
        return heightBytes == 4 ? rgb | (data.get(i + 3) & 0xFF) << 24 : rgb | 0xFF000000;
    }

    private static Path dir() {
        return Path.of(MiddleEarthMapConfigs.MOD_DATA, "regioncache", "i_" + MiddleEarthMapConfigs.MAP_ITERATION);
    }

    private static Path fileFor(File biomeFile, File heightFile, int rx, int rz) {
        String key = Long.toHexString(stamp(biomeFile) * 31 + stamp(heightFile) * 1_000_003L + VERSION);
        return dir().resolve(rx + "_" + rz + "_" + key + ".bin");
    }

    /** the region's store, baked first if needed; null when neither image exists or the bake failed */
    static MapRegionStore open(String biomePath, String heightPath, int rx, int rz) {
        File biomeFile = new File(biomePath), heightFile = new File(heightPath);
        if (!biomeFile.exists() && !heightFile.exists()) return null;
        try {
            Path dir = dir();
            String stem = rx + "_" + rz + "_";
            Path file = fileFor(biomeFile, heightFile, rx, rz);
            if (!Files.exists(file)) bake(dir, stem, file, biomePath, heightPath);
            MapRegionStore store;
            try (FileChannel ch = FileChannel.open(file, StandardOpenOption.READ)) {
                MappedByteBuffer data = ch.map(FileChannel.MapMode.READ_ONLY, 0, ch.size());
                data.order(ByteOrder.LITTLE_ENDIAN);
                store = new MapRegionStore(data);
            }
            if (VERIFY) store.verify(biomePath, heightPath, rx, rz);
            return store;
        } catch (IOException | RuntimeException e) {
            if (lowDisk) LOGGER.debug("Map region {}_{} kept on the heap: low disk space", rx, rz);
            else LOGGER.error("Map region {}_{} can't be baked to a mapped file, keeping its images on the heap", rx, rz, e);
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    // Regions are baked ahead on one low-priority thread, so walking into new land rarely waits for a PNG decode: the
    // neighbours of every region touched. The whole map would be ~36 MB a region (~9 GB), so the rest of the map is
    // only swept with -Dmiddleearth.prebakeRegions=all; =false turns baking ahead off. It takes one of the two bake
    // permits at a time, so a lookup that must bake never waits behind it.
    private static final String PREBAKE_MODE = System.getProperty("middleearth.prebakeRegions", "neighbours");
    private static final boolean PREBAKE = !"false".equals(PREBAKE_MODE);
    private static final boolean PREBAKE_ALL = "all".equals(PREBAKE_MODE);
    // free disk a bake leaves untouched beyond its own file, so the cache never fills the drive the world saves to
    private static final long DISK_RESERVE = 1L << 30;
    private static volatile boolean lowDisk;
    private static final java.util.concurrent.LinkedBlockingDeque<Long> AHEAD = new java.util.concurrent.LinkedBlockingDeque<>();
    private static final java.util.Set<Long> QUEUED = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static volatile Thread baker;
    private static final long[] RETRY_DELAYS_MS = {5_000, 30_000};
    private static final java.util.Map<Long, Integer> FAILED = new java.util.concurrent.ConcurrentHashMap<>();
    /** Called with each region's key as the baker takes it, before anything is read; tests set it. */
    public static volatile java.util.function.LongConsumer bakeHook;

    /** a region was just loaded: its neighbours go to the front of the queue, and the baker starts on first use */
    static void touched(int rx, int rz) {
        if (!PREBAKE) return;
        int n = regionsPerSide();
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) {
                int x = rx + dx, z = rz + dz;
                if ((dx != 0 || dz != 0) && x >= 0 && z >= 0 && x < n && z < n) AHEAD.offerFirst(pack(x, z));
            }
        if (baker == null) startBaker(rx, rz);
    }

    private static synchronized void startBaker(int rx, int rz) {
        if (baker != null) return;
        if (PREBAKE_ALL) {
            int n = regionsPerSide();
            java.util.List<Long> all = new java.util.ArrayList<>();
            for (int x = 0; x < n; x++) for (int z = 0; z < n; z++) all.add(pack(x, z));
            all.sort(java.util.Comparator.comparingLong(k -> (long) Math.abs((int) (k >> 32) - rx) + Math.abs((int) (long) k - rz)));
            AHEAD.addAll(all);
        }
        Thread t = new Thread(MapRegionStore::bakeAhead, "ME region baker");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.setUncaughtExceptionHandler((thread, e) -> {
            LOGGER.error("The map region baker stopped; it starts again when new land is loaded", e);
            baker = null;
        });
        baker = t;
        t.start();
    }

    private static void bakeAhead() {
        try {
            while (true) {
                long k = AHEAD.takeFirst();
                if (lowDisk || !QUEUED.add(k)) continue;
                try {
                    bakeQueued(k);
                    FAILED.remove(k);
                } catch (OutOfMemoryError e) {
                    retryLater(k);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void bakeQueued(long k) {
        java.util.function.LongConsumer hook = bakeHook;
        if (hook != null) hook.accept(k);
        int x = (int) (k >> 32), z = (int) k;
        String biomePath = biomePath(x, z), heightPath = heightPath(x, z);
        File biomeFile = new File(biomePath), heightFile = new File(heightPath);
        if (!biomeFile.exists() && !heightFile.exists()) return;
        Path file = fileFor(biomeFile, heightFile, x, z);
        if (Files.exists(file)) return;
        try {
            bake(dir(), x + "_" + z + "_", file, biomePath, heightPath);
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Map region {}_{} couldn't be baked ahead; it will be baked when first used", x, z, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // a bake that ran out of memory waits, then goes to the back of the queue; after the last retry it bakes on first use
    private static void retryLater(long k) throws InterruptedException {
        int failures = FAILED.merge(k, 1, Integer::sum);
        long delay = retryDelayMs(failures);
        int x = (int) (k >> 32), z = (int) k;
        if (delay < 0) {
            FAILED.remove(k);
            LOGGER.warn("Map region {}_{} ran out of memory baking ahead {} times; it will be baked when first used", x, z, failures - 1);
            return;
        }
        if (failures == 1) LOGGER.warn("Map region {}_{} ran out of memory baking ahead; trying again in {} s", x, z, delay / 1000);
        QUEUED.remove(k);
        Thread.sleep(delay);
        AHEAD.offerLast(k);
    }

    /** The wait before a region whose bake ran out of memory is tried again, after this many failures; -1 to stop. */
    public static long retryDelayMs(int failures) {
        return failures >= 1 && failures <= RETRY_DELAYS_MS.length ? RETRY_DELAYS_MS[failures - 1] : -1;
    }

    /** Puts one region at the front of the bake-ahead queue, even one queued before, and starts the baker. */
    public static void bakeAheadNow(int rx, int rz) {
        long k = pack(rx, rz);
        QUEUED.remove(k);
        AHEAD.offerFirst(k);
        if (baker == null) startBaker(rx, rz);
    }

    /** Where the store for a region's current images lives (it may not be baked yet). */
    public static Path regionFile(int rx, int rz) {
        return fileFor(new File(biomePath(rx, rz)), new File(heightPath(rx, rz)), rx, rz);
    }

    public static String biomePath(int rx, int rz) {
        return MiddleEarthMapConfigs.BIOME_PATH.formatted(MiddleEarthMapConfigs.MAP_ITERATION) + MiddleEarthMapConfigs.IMAGE_NAME.formatted(rx, rz);
    }

    public static String heightPath(int rx, int rz) {
        return MiddleEarthMapConfigs.HEIGHT_PATH + MiddleEarthMapConfigs.IMAGE_NAME.formatted(rx, rz);
    }

    private static int regionsPerSide() {
        return MiddleEarthMapConfigs.FULL_MAP_SIZE / (MiddleEarthMapConfigs.REGION_SIZE * MiddleEarthMapConfigs.PIXEL_WEIGHT);
    }

    private static long pack(int x, int z) {
        return (long) x << 32 | (z & 0xFFFFFFFFL);
    }

    // -Dmiddleearth.verifyRegionStore=true: every store opened is checked pixel by pixel against its PNGs (slow, tests only)
    private static final boolean VERIFY = Boolean.getBoolean("middleearth.verifyRegionStore");

    private void verify(String biomePath, String heightPath, int rx, int rz) {
        BufferedImage b = FileUtils.getInstance().getRunImage(biomePath), h = FileUtils.getInstance().getRunImage(heightPath);
        long bad = 0, checked = 0;
        for (int y = 0; y < height; y++)
            for (int x = 0; x < width; x++) {
                if (b != null) {
                    MapBasedCustomBiome want;
                    try {
                        want = MapBasedBiomePool.getBiomeByColor(b.getRGB(x, y));
                    } catch (RuntimeException e) {
                        want = MapBasedBiomePool.defaultBiome;
                    }
                    checked++;
                    if (biome(x, y) != want) bad++;
                }
                if (h != null) {
                    checked++;
                    if (heightRgb(x, y) != h.getRGB(x, y)) bad++;
                }
            }
        if (bad == 0) LOGGER.info("Region store {}_{} verified: {} lookups match the images", rx, rz, checked);
        else LOGGER.error("Region store {}_{} MISMATCH: {} of {} lookups differ from the images", rx, rz, bad, checked);
    }

    private static long stamp(File f) {
        return f.exists() ? f.length() * 1_000_000_007L + f.lastModified() : 0;
    }

    private static void bake(Path dir, String stem, Path file, String biomePath, String heightPath) throws IOException, InterruptedException {
        BAKES.acquire();
        try {
            if (Files.exists(file)) return;
            Files.createDirectories(dir);
            checkDiskSpace(dir);
            Path tmp = dir.resolve(stem + "tmp" + ThreadLocalRandom.current().nextInt(1 << 30));
            boolean moved = false;
            try {
                writeStore(tmp, biomePath, heightPath);
                try {
                    Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE);
                    moved = true;
                } catch (IOException e) {
                    // another process baked the same region first and may have it mapped
                    if (!Files.exists(file)) throw e;
                }
            } finally {
                if (!moved) Files.deleteIfExists(tmp);
            }
            deleteOlderBakes(dir, stem, file);
        } finally {
            BAKES.release();
        }
    }

    // checked before decoding: the largest a region's file can be (2-byte indices, 4-byte heights)
    private static void checkDiskSpace(Path dir) throws IOException {
        long size = (long) MiddleEarthMapConfigs.REGION_SIZE * MiddleEarthMapConfigs.REGION_SIZE * 6 + (1 << 20);
        long free = Files.getFileStore(dir).getUsableSpace();
        if (free < size + DISK_RESERVE) {
            if (!lowDisk) LOGGER.warn("Under {} MB of free disk space left: map regions are no longer cached to disk", (size + DISK_RESERVE) >> 20);
            lowDisk = true;
            throw new IOException("not enough free disk space for the region cache (%d MB free)".formatted(free >> 20));
        }
        lowDisk = false;
    }

    // older bakes of this region (an earlier map) go; a file still mapped somewhere stays until next time
    private static void deleteOlderBakes(Path dir, String stem, Path file) throws IOException {
        try (DirectoryStream<Path> old = Files.newDirectoryStream(dir, stem + "*")) {
            for (Path p : old) {
                if (p.equals(file)) continue;
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                    // still mapped by this or another process
                }
            }
        }
    }

    /**
     * Writes the store for these images to {@code out}, a new file: streamed, or decoded whole when streaming fails for
     * any reason (a PNG not in the streamed form, damage, sizes that only disagree in a damaged header), so the result is
     * always what the whole decode gives. Only one image is read at a time, a strip of rows into one reused array.
     */
    public static void writeStore(Path out, String biomePath, String heightPath) throws IOException {
        try {
            writeStore(out, biomePath, heightPath, Decode.STREAMED);
        } catch (IOException e) {
            if (DECODED_WHOLE.add(biomePath + "|" + heightPath))
                LOGGER.info("Map images {} and {} decoded whole for their bake: {}", biomePath, heightPath, e.getMessage());
            Files.deleteIfExists(out);
            writeStore(out, biomePath, heightPath, Decode.WHOLE);
        }
    }

    /** As writeStore, reading the images only the given way: STREAMED throws Unsupported for a PNG it can't stream. */
    public static void writeStore(Path out, String biomePath, String heightPath, Decode decode) throws IOException {
        MapImage biomeImage = MapImage.open(biomePath, decode);
        MapImage heightImage = biomeImage == null ? MapImage.open(heightPath, decode) : null;
        MapImage first = biomeImage != null ? biomeImage : heightImage;
        if (first == null) throw new IOException("neither map image can be read");
        int w = first.width, h = first.height;
        int[] strip = new int[w * Math.min(h, STRIP_ROWS)];
        Int2IntOpenHashMap palette = new Int2IntOpenHashMap();
        IntArrayList paletteRgb = new IntArrayList();
        if (biomeImage != null) collectPalette(biomeImage, strip, palette, paletteRgb);
        if (paletteRgb.size() > 65536) throw new IOException("more than 65536 biome colours");
        int indexBytes = paletteRgb.size() > 256 ? 2 : 1;
        try (FileChannel ch = FileChannel.open(out, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            ByteBuffer buf = ByteBuffer.allocateDirect(1 << 20).order(ByteOrder.LITTLE_ENDIAN);
            // the height bytes are filled in once the height image has been read
            buf.putInt(MAGIC).putInt(VERSION).putInt(w).putInt(h).putInt(paletteRgb.size()).putInt(indexBytes).putInt(0);
            for (int i = 0; i < paletteRgb.size(); i++) {
                if (buf.remaining() < 4) drain(ch, buf);
                buf.putInt(paletteRgb.getInt(i));
            }
            if (biomeImage != null) {
                writeIndices(ch, buf, biomeImage, strip, palette, indexBytes);
                biomeImage = null;
                heightImage = MapImage.open(heightPath, decode);
            }
            int heightBytes = 0;
            if (heightImage != null) {
                if (heightImage.width != w || heightImage.height != h) throw new IOException("biome and height images differ in size");
                heightBytes = hasTransparency(heightImage, strip) ? 4 : 3;
                writeHeights(ch, buf, heightImage, strip, heightBytes);
            }
            drain(ch, buf);
            ch.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(0, heightBytes), HEIGHT_BYTES_OFFSET);
            ch.force(false);
        }
    }

    // one map image: its size, and its pixels a strip at a time, from the PNG (a new reader per pass) or a whole decode
    private static final class MapImage {
        final int width, height;
        final boolean mayHaveAlpha;
        private final Path file;
        private final BufferedImage whole;

        private MapImage(Path file, BufferedImage whole, int width, int height, boolean mayHaveAlpha) {
            this.file = file;
            this.whole = whole;
            this.width = width;
            this.height = height;
            this.mayHaveAlpha = mayHaveAlpha;
        }

        // null when the file is missing or (decoded whole) unreadable, as getRunImage gives
        static MapImage open(String path, Decode decode) throws IOException {
            if (decode == Decode.WHOLE) {
                BufferedImage image = FileUtils.getInstance().getRunImage(path);
                return image == null ? null : new MapImage(null, image, image.getWidth(), image.getHeight(), true);
            }
            Path file = Path.of(path);
            if (!Files.exists(file)) return null;
            try (StripPngReader reader = StripPngReader.open(file)) {
                return new MapImage(file, null, reader.width(), reader.height(), reader.hasAlpha());
            }
        }

        // the getRGB values in row order, a strip of rows at a time
        void forEachStrip(int[] strip, Strip each) throws IOException {
            int rows = strip.length / width;
            if (whole != null) {
                for (int y = 0; y < height; y += rows) {
                    int n = Math.min(rows, height - y);
                    whole.getRGB(0, y, width, n, strip, 0, width);
                    each.accept(strip, n * width);
                }
                return;
            }
            try (StripPngReader reader = StripPngReader.open(file)) {
                if (reader.width() != width || reader.height() != height) throw new StripPngReader.Unsupported("changed while baking");
                for (int y = 0; y < height; y += rows) {
                    int n = Math.min(rows, height - y);
                    reader.readRows(strip, n);
                    each.accept(strip, n * width);
                }
            }
        }
    }

    private interface Strip {
        void accept(int[] argb, int count) throws IOException;
    }

    // each colour's index is the order it is first met in
    private static void collectPalette(MapImage image, int[] strip, Int2IntOpenHashMap palette, IntArrayList paletteRgb) throws IOException {
        image.forEachStrip(strip, (argb, count) -> {
            for (int i = 0; i < count; i++) {
                if (palette.containsKey(argb[i])) continue;
                palette.put(argb[i], paletteRgb.size());
                paletteRgb.add(argb[i]);
            }
        });
    }

    private static void writeIndices(FileChannel ch, ByteBuffer buf, MapImage image, int[] strip, Int2IntOpenHashMap palette, int indexBytes) throws IOException {
        image.forEachStrip(strip, (argb, count) -> {
            for (int i = 0; i < count; i++) {
                if (buf.remaining() < 2) drain(ch, buf);
                int index = palette.get(argb[i]);
                if (indexBytes == 1) buf.put((byte) index);
                else buf.putShort((short) index);
            }
        });
    }

    // a PNG without an alpha channel gives opaque pixels only, so needs no pass
    private static boolean hasTransparency(MapImage image, int[] strip) throws IOException {
        if (!image.mayHaveAlpha) return false;
        boolean[] any = new boolean[1];
        image.forEachStrip(strip, (argb, count) -> {
            for (int i = 0; i < count && !any[0]; i++) if (argb[i] >>> 24 != 0xFF) any[0] = true;
        });
        return any[0];
    }

    private static void writeHeights(FileChannel ch, ByteBuffer buf, MapImage image, int[] strip, int heightBytes) throws IOException {
        image.forEachStrip(strip, (argb, count) -> {
            for (int i = 0; i < count; i++) {
                if (buf.remaining() < 4) drain(ch, buf);
                int v = argb[i];
                buf.put((byte) (v >> 16)).put((byte) (v >> 8)).put((byte) v);
                if (heightBytes == 4) buf.put((byte) (v >>> 24));
            }
        });
    }

    private static void drain(FileChannel ch, ByteBuffer buf) throws IOException {
        buf.flip();
        while (buf.hasRemaining()) ch.write(buf);
        buf.clear();
    }
}

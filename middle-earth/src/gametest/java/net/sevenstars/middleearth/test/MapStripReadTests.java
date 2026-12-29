package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import com.sun.management.ThreadMXBean;
import net.minecraft.test.TestContext;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.generation.map.MapRegionStore;
import net.sevenstars.middleearth.features.generation.map.StripPngReader;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Transparency;
import java.awt.color.ColorSpace;
import java.awt.image.BufferedImage;
import java.awt.image.ComponentColorModel;
import java.awt.image.DataBuffer;
import java.awt.image.WritableRaster;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.stream.Stream;
import java.util.zip.CRC32;
import java.util.zip.DeflaterOutputStream;

/**
 * The streamed PNG reader gives every pixel as ImageIO's getRGB does, on a fixed sample of the real map files and on
 * made-up images that use every row filter; a region baked streamed is byte for byte the region baked from whole
 * decodes, holds under 4 MB on the heap and is not much slower; and anything not in the streamed form, or damaged,
 * goes to the whole decode with the same result.
 */
public class MapStripReadTests {
    private static final int ROWS = 64;
    private static final long BAKE_HEAP_LIMIT = 4L << 20;
    private static final double SLOWER_LIMIT = 1.25;
    private static final int TIMED_RUNS = 3;
    private static final int IHDR_HEIGHT_AT = 8 + 8 + 4;

    // the smallest, middle and largest file of each folder: open sea, mixed land and the busiest region, both colour types
    private static List<Path> sample() throws IOException {
        List<Path> out = new ArrayList<>();
        for (String any : new String[]{MapRegionStore.biomePath(0, 0), MapRegionStore.heightPath(0, 0)}) {
            Path dir = Path.of(any).getParent();
            if (!Files.isDirectory(dir)) continue;
            List<Path> files;
            try (Stream<Path> s = Files.list(dir)) {
                files = new ArrayList<>(s.filter(p -> p.toString().endsWith(".png")).toList());
            }
            files.sort(Comparator.comparingLong(MapStripReadTests::size));
            if (files.isEmpty()) continue;
            out.add(files.getFirst());
            out.add(files.get(files.size() / 2));
            out.add(files.getLast());
        }
        return out;
    }

    private static long size(Path p) {
        try {
            return Files.size(p);
        } catch (IOException e) {
            return 0;
        }
    }

    @GameTest(maxTicks = 100)
    public void stripsMatchImageIoOnTheMap(TestContext context) {
        boolean sawAlpha = false, sawOpaque = false;
        try {
            List<Path> files = sample();
            context.assertTrue(!files.isEmpty(), "no map images to read");
            for (Path file : files) {
                boolean alpha = compare(context, file, Files.readAllBytes(file));
                sawAlpha |= alpha;
                sawOpaque |= !alpha;
            }
        } catch (IOException e) {
            throw new AssertionError("map image read failed", e);
        }
        context.assertTrue(sawAlpha && sawOpaque, "the sample did not cover both colour types");
        context.complete();
    }

    // every strip equals getRGB on the whole decode; returns whether the file has an alpha channel
    private static boolean compare(TestContext context, Path file, byte[] png) throws IOException {
        BufferedImage whole = ImageIO.read(new ByteArrayInputStream(png));
        try (StripPngReader reader = StripPngReader.open(file)) {
            int w = reader.width(), h = reader.height();
            context.assertTrue(whole.getWidth() == w && whole.getHeight() == h, file + ": size differs");
            int[] strip = new int[w * ROWS], want = new int[w * ROWS];
            for (int y = 0; y < h; y += ROWS) {
                int n = Math.min(ROWS, h - y);
                reader.readRows(strip, n);
                whole.getRGB(0, y, w, n, want, 0, w);
                for (int i = 0; i < n * w; i++)
                    if (strip[i] != want[i])
                        throw new AssertionError(file + ": pixel " + (i % w) + "," + (y + i / w) + " is " + Integer.toHexString(strip[i])
                                + ", getRGB gives " + Integer.toHexString(want[i]));
            }
            long rows = 0;
            for (long c : reader.filterCounts()) rows += c;
            context.assertTrue(rows == h, file + ": filter counts don't add up to the rows");
            return reader.hasAlpha();
        }
    }

    @GameTest(maxTicks = 100)
    public void streamedBakeMatchesWholeBake(TestContext context) {
        int compared = 0;
        try {
            Path dir = Files.createTempDirectory("me-strip-bake");
            ThreadMXBean threads = (ThreadMXBean) ManagementFactory.getThreadMXBean();
            for (int[] r : regionsToBake()) {
                String biome = MapRegionStore.biomePath(r[0], r[1]), height = MapRegionStore.heightPath(r[0], r[1]);
                Path streamed = dir.resolve("streamed.bin"), whole = dir.resolve("whole.bin");
                // once each first, so the timed runs compare warm code; then the best of a few timed bakes each
                bake(streamed, biome, height, MapRegionStore.Decode.STREAMED);
                bake(whole, biome, height, MapRegionStore.Decode.WHOLE);
                long heapBefore = threads.getCurrentThreadAllocatedBytes();
                bake(streamed, biome, height, MapRegionStore.Decode.STREAMED);
                long heap = threads.getCurrentThreadAllocatedBytes() - heapBefore;
                long streamedNanos = Long.MAX_VALUE, wholeNanos = Long.MAX_VALUE;
                for (int run = 0; run < TIMED_RUNS; run++) {
                    long t0 = System.nanoTime();
                    bake(streamed, biome, height, MapRegionStore.Decode.STREAMED);
                    streamedNanos = Math.min(streamedNanos, System.nanoTime() - t0);
                    long t1 = System.nanoTime();
                    bake(whole, biome, height, MapRegionStore.Decode.WHOLE);
                    wholeNanos = Math.min(wholeNanos, System.nanoTime() - t1);
                }
                String region = "region " + r[0] + "_" + r[1];
                String numbers = region + ": best of " + TIMED_RUNS + ", streamed bake " + streamedNanos / 1_000_000 + " ms, "
                        + (heap >> 10) + " KB on the heap; whole bake " + wholeNanos / 1_000_000 + " ms";
                MiddleEarth.LOGGER.logInfoMsg(numbers);
                context.assertEquals(-1L, Files.mismatch(streamed, whole), region + ": streamed bake differs from the whole bake");
                context.assertTrue(heap <= BAKE_HEAP_LIMIT, "over the heap limit: " + numbers);
                context.assertTrue(streamedNanos <= wholeNanos * SLOWER_LIMIT, "streamed over 1.25x the whole bake: " + numbers);
                Files.delete(streamed);
                Files.delete(whole);
                compared++;
            }
            Files.delete(dir);
        } catch (IOException e) {
            throw new AssertionError("region bake failed", e);
        }
        context.assertTrue(compared > 0, "no map region to bake");
        context.complete();
    }

    private static void bake(Path out, String biome, String height, MapRegionStore.Decode decode) throws IOException {
        Files.deleteIfExists(out);
        MapRegionStore.writeStore(out, biome, height, decode);
    }

    // the regions of the smallest and the largest biome image that also have a height image
    private static List<int[]> regionsToBake() throws IOException {
        Path dir = Path.of(MapRegionStore.biomePath(0, 0)).getParent();
        List<int[]> found = new ArrayList<>();
        if (!Files.isDirectory(dir)) return found;
        List<Path> files;
        try (Stream<Path> s = Files.list(dir)) {
            files = new ArrayList<>(s.filter(p -> p.getFileName().toString().matches("\\d+_\\d+\\.png")).toList());
        }
        files.sort(Comparator.comparingLong(MapStripReadTests::size));
        for (Path p : files.isEmpty() ? List.<Path>of() : List.of(files.getFirst(), files.getLast())) {
            String[] xz = p.getFileName().toString().replace(".png", "").split("_");
            int x = Integer.parseInt(xz[0]), z = Integer.parseInt(xz[1]);
            if (Files.exists(Path.of(MapRegionStore.heightPath(x, z)))) found.add(new int[]{x, z});
        }
        return found;
    }

    @GameTest(maxTicks = 100)
    public void everyFilterDecodes(TestContext context) {
        long[] seen = new long[5];
        Random random = new Random(42);
        try {
            Path dir = Files.createTempDirectory("me-strip-filters");
            int k = 0;
            for (int width : new int[]{1, 7, 333})
                for (boolean alpha : new boolean[]{false, true})
                    for (int pattern = 0; pattern < 3; pattern++) {
                        BufferedImage image = pattern(width, 97, alpha, pattern, random);
                        // ImageIO's own writer, and one that gives each row the next of the five filters
                        Path written = dir.resolve(k++ + ".png"), filtered = dir.resolve(k++ + ".png");
                        ImageIO.write(image, "png", written.toFile());
                        Files.write(filtered, everyFilterPng(image, alpha));
                        for (Path file : List.of(written, filtered)) {
                            compare(context, file, Files.readAllBytes(file));
                            try (StripPngReader reader = StripPngReader.open(file)) {
                                reader.readRows(new int[width * reader.height()], reader.height());
                                long[] c = reader.filterCounts();
                                for (int i = 0; i < 5; i++) seen[i] += c[i];
                            }
                            Files.delete(file);
                        }
                    }
            Files.delete(dir);
        } catch (IOException e) {
            throw new AssertionError("filter images failed", e);
        }
        int kinds = 0;
        for (long c : seen) if (c > 0) kinds++;
        context.assertTrue(kinds == 5, "only " + kinds + " of the 5 filter types were read");
        context.complete();
    }

    // an 8-bit truecolour PNG whose row y uses filter y % 5, so every filter is decoded against every neighbour
    private static byte[] everyFilterPng(BufferedImage image, boolean alpha) throws IOException {
        int w = image.getWidth(), h = image.getHeight(), bpp = alpha ? 4 : 3, stride = w * bpp;
        byte[] previous = new byte[stride], row = new byte[stride], raw = new byte[h * (stride + 1)];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int argb = image.getRGB(x, y), i = x * bpp;
                row[i] = (byte) (argb >> 16);
                row[i + 1] = (byte) (argb >> 8);
                row[i + 2] = (byte) argb;
                if (alpha) row[i + 3] = (byte) (argb >>> 24);
            }
            int filter = y % 5, at = y * (stride + 1);
            raw[at] = (byte) filter;
            for (int i = 0; i < stride; i++) {
                int a = i >= bpp ? row[i - bpp] & 0xFF : 0, b = previous[i] & 0xFF, c = i >= bpp ? previous[i - bpp] & 0xFF : 0;
                int predicted = switch (filter) {
                    case 1 -> a;
                    case 2 -> b;
                    case 3 -> (a + b) >>> 1;
                    case 4 -> paeth(a, b, c);
                    default -> 0;
                };
                raw[at + 1 + i] = (byte) (row[i] - predicted);
            }
            byte[] done = previous;
            previous = row;
            row = done;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(new byte[]{(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'});
        chunk(out, "IHDR", ByteBuffer.allocate(13).putInt(w).putInt(h).put((byte) 8).put((byte) (alpha ? 6 : 2)).put((byte) 0).put((byte) 0).put((byte) 0).array());
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        try (DeflaterOutputStream deflate = new DeflaterOutputStream(packed)) {
            deflate.write(raw);
        }
        chunk(out, "IDAT", packed.toByteArray());
        chunk(out, "IEND", new byte[0]);
        return out.toByteArray();
    }

    private static int paeth(int a, int b, int c) {
        int p = a + b - c, pa = Math.abs(p - a), pb = Math.abs(p - b), pc = Math.abs(p - c);
        if (pa <= pb && pa <= pc) return a;
        return pb <= pc ? b : c;
    }

    private static void chunk(ByteArrayOutputStream out, String type, byte[] body) {
        ByteBuffer chunk = ByteBuffer.allocate(12 + body.length).putInt(body.length).put(type.getBytes(StandardCharsets.US_ASCII)).put(body);
        CRC32 crc = new CRC32();
        crc.update(chunk.array(), 4, 4 + body.length);
        chunk.putInt((int) crc.getValue());
        out.writeBytes(chunk.array());
    }

    // noise (alpha random, zero included), a gradient, or flat with a few dots
    private static BufferedImage pattern(int w, int h, boolean alpha, int pattern, Random random) {
        BufferedImage image = new BufferedImage(w, h, alpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int argb = switch (pattern) {
                    case 0 -> random.nextInt();
                    case 1 -> 0x80000000 | (x * 255 / Math.max(1, w - 1)) << 16 | (y * 2 & 0xFF) << 8 | ((x + y) & 0xFF);
                    default -> random.nextInt(50) == 0 ? 0xFF123456 : 0xFF2A6B3C;
                };
                image.setRGB(x, y, argb);
            }
        return image;
    }

    @GameTest(maxTicks = 100)
    public void otherFormsAndDamageDecodeWhole(TestContext context) {
        Random random = new Random(7);
        try {
            Path dir = Files.createTempDirectory("me-strip-fallback");
            byte[] plain = png(pattern(61, 40, false, 1, random), false);
            byte[] biome = png(biomeLike(61, 40, random), false);
            byte[] withGamma = insertAfterHeader(plain, "gAMA", ByteBuffer.allocate(4).putInt(45455).array());
            byte[] wide = png(sixteenBit(61, 40), false);
            byte[] interlaced = png(pattern(61, 40, true, 0, random), true);
            byte[] badCrc = plain.clone();
            badCrc[badCrc.length - 20] ^= 0x55;
            byte[] taller = setHeight(plain, 41), shorter = setHeight(plain, 39);
            byte[] cut = Arrays.copyOf(plain, plain.length - 30);
            String[] names = {"gamma", "16-bit", "interlaced", "bad CRC", "header taller", "header shorter", "cut short"};
            byte[][] heights = {withGamma, wide, interlaced, badCrc, taller, shorter, cut};
            Path biomeFile = dir.resolve("biome.png");
            Files.write(biomeFile, biome);
            for (int i = 0; i < names.length; i++) {
                Path heightFile = dir.resolve(i + ".png");
                Files.write(heightFile, heights[i]);
                boolean refused = false;
                try (StripPngReader reader = StripPngReader.open(heightFile)) {
                    reader.readRows(new int[reader.width() * reader.height()], reader.height());
                } catch (StripPngReader.Unsupported e) {
                    refused = true;
                }
                context.assertTrue(refused, names[i] + ": the streamed reader took it");
                // a store from a damaged file needs only to come out as the whole decode gives it, or fail the same way
                Path fallback = dir.resolve("fallback.bin"), whole = dir.resolve("whole.bin");
                String wholeFailed = bakeOrFailure(whole, biomeFile, heightFile, MapRegionStore.Decode.WHOLE);
                String fallbackFailed = bakeOrFailure(fallback, biomeFile, heightFile, null);
                context.assertTrue(Objects.equals(wholeFailed, fallbackFailed), names[i] + ": whole " + wholeFailed + ", fallback " + fallbackFailed);
                if (wholeFailed == null) context.assertEquals(-1L, Files.mismatch(fallback, whole), names[i] + ": the fallback store differs");
                Files.deleteIfExists(fallback);
                Files.deleteIfExists(whole);
                Files.delete(heightFile);
            }
            Files.delete(biomeFile);
            Files.delete(dir);
        } catch (IOException e) {
            throw new AssertionError("fallback images failed", e);
        }
        context.complete();
    }

    // null when the bake worked, else the failure's class; decode null for the release path (streamed, then whole)
    private static String bakeOrFailure(Path out, Path biome, Path height, MapRegionStore.Decode decode) {
        try {
            Files.deleteIfExists(out);
            if (decode == null) MapRegionStore.writeStore(out, biome.toString(), height.toString());
            else MapRegionStore.writeStore(out, biome.toString(), height.toString(), decode);
            return null;
        } catch (IOException | RuntimeException e) {
            return e.getClass().getSimpleName() + ": " + e.getMessage();
        }
    }

    private static BufferedImage biomeLike(int w, int h, Random random) {
        BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        int[] colours = new int[12];
        for (int i = 0; i < colours.length; i++) colours[i] = 0xFF000000 | random.nextInt(0x1000000);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) image.setRGB(x, y, colours[(x / 9 + y / 7) % colours.length]);
        return image;
    }

    private static BufferedImage sixteenBit(int w, int h) {
        ComponentColorModel model = new ComponentColorModel(ColorSpace.getInstance(ColorSpace.CS_sRGB), false, false, Transparency.OPAQUE, DataBuffer.TYPE_USHORT);
        WritableRaster raster = model.createCompatibleWritableRaster(w, h);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) raster.setPixel(x, y, new int[]{x * 1000, y * 1500, 30000});
        return new BufferedImage(model, raster, false, null);
    }

    private static byte[] png(BufferedImage image, boolean interlaced) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageWriter writer = ImageIO.getImageWritersByFormatName("png").next();
        try (ImageOutputStream out = ImageIO.createImageOutputStream(bytes)) {
            writer.setOutput(out);
            ImageWriteParam param = writer.getDefaultWriteParam();
            if (interlaced) param.setProgressiveMode(ImageWriteParam.MODE_DEFAULT);
            else param.setProgressiveMode(ImageWriteParam.MODE_DISABLED);
            writer.write(null, new IIOImage(image, null, null), param);
        } finally {
            writer.dispose();
        }
        return bytes.toByteArray();
    }

    // a chunk with a correct CRC, placed straight after the 8-byte signature and the 25-byte header chunk
    private static byte[] insertAfterHeader(byte[] png, String type, byte[] body) {
        int at = 8 + 25;
        ByteBuffer chunk = ByteBuffer.allocate(12 + body.length).putInt(body.length).put(type.getBytes(StandardCharsets.US_ASCII)).put(body);
        CRC32 crc = new CRC32();
        crc.update(chunk.array(), 4, 4 + body.length);
        chunk.putInt((int) crc.getValue());
        byte[] out = new byte[png.length + chunk.capacity()];
        System.arraycopy(png, 0, out, 0, at);
        System.arraycopy(chunk.array(), 0, out, at, chunk.capacity());
        System.arraycopy(png, at, out, at + chunk.capacity(), png.length - at);
        return out;
    }

    // the header's height changed, its CRC made right again, so only the image data's length is wrong
    private static byte[] setHeight(byte[] png, int height) {
        byte[] out = png.clone();
        ByteBuffer.wrap(out).putInt(IHDR_HEIGHT_AT, height);
        CRC32 crc = new CRC32();
        crc.update(out, 12, 17);
        ByteBuffer.wrap(out).putInt(8 + 8 + 13, (int) crc.getValue());
        return out;
    }
}

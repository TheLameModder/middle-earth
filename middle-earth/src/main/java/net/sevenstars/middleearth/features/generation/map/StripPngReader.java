package net.sevenstars.middleearth.features.generation.map;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.CRC32;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * Reads a map PNG a few rows at a time, giving each pixel exactly as BufferedImage.getRGB gives it, so a region bake
 * never holds a whole decoded image. Only the form every map file has is read: 8-bit truecolour with or without alpha,
 * not interlaced, with no chunks that would change getRGB's colours (palette, transparency, gamma, colour profile).
 * Anything else throws Unsupported, and so does any damage: a bad CRC, or image data shorter or longer than the header
 * says. The caller then decodes the file whole the usual way. One reader per pass over a file, one thread.
 */
public final class StripPngReader implements AutoCloseable {
    /** The file is not in the form this reader takes, or is damaged; decode it whole instead. */
    public static final class Unsupported extends IOException {
        Unsupported(String why) {
            super(why);
        }
    }

    private static final long SIGNATURE = 0x89504E470D0A1A0AL;
    private static final int IHDR = 0x49484452, IDAT = 0x49444154, IEND = 0x49454E44;
    // ancillary chunks that leave getRGB's values as stored
    private static final int[] HARMLESS = {0x74455874 /* tEXt */, 0x7A545874 /* zTXt */, 0x69545874 /* iTXt */,
            0x74494D45 /* tIME */, 0x70485973 /* pHYs */};
    private static final int IHDR_LENGTH = 13;
    private static final int TRUECOLOUR = 2, TRUECOLOUR_ALPHA = 6;
    private static final int MAX_SIDE = 1 << 14;
    private static final int FILTERS = 5;
    private static final int FILE_BUFFER = 1 << 16, INPUT_BUFFER = 1 << 14;

    private final DataInputStream in;
    private final CRC32 crc = new CRC32();
    private final byte[] input = new byte[INPUT_BUFFER];
    private final byte[] one = new byte[1];
    private final long[] filterCounts = new long[FILTERS];
    private final int width, height, channels;
    private final Inflater inflater;
    private byte[] previous, current;
    private int rowsRead, chunkLeft;
    private boolean inImageData, imageDataEnded;
    // the chunk met after the image data, its type read and its body not yet
    private int pendingType, pendingLength;

    private StripPngReader(DataInputStream in) throws IOException {
        this.in = in;
        if (in.readLong() != SIGNATURE) throw new Unsupported("not a PNG");
        if (in.readInt() != IHDR_LENGTH || startChunk() != IHDR) throw new Unsupported("no header first");
        byte[] header = new byte[IHDR_LENGTH];
        readChunkBytes(header, IHDR_LENGTH);
        endChunk();
        width = readInt(header, 0);
        height = readInt(header, 4);
        int depth = header[8], colour = header[9], compression = header[10], filter = header[11], interlace = header[12];
        if (width <= 0 || height <= 0 || width > MAX_SIDE || height > MAX_SIDE) throw new Unsupported("size " + width + "x" + height);
        if (depth != 8 || (colour != TRUECOLOUR && colour != TRUECOLOUR_ALPHA)) throw new Unsupported("depth " + depth + ", colour type " + colour);
        if (compression != 0 || filter != 0 || interlace != 0) throw new Unsupported("compression, filter or interlace method");
        channels = colour == TRUECOLOUR ? 3 : 4;
        previous = new byte[width * channels];
        current = new byte[width * channels];
        inflater = new Inflater();
    }

    /** Opens a PNG and reads its header; throws Unsupported when it isn't in the streamed form. */
    public static StripPngReader open(Path file) throws IOException {
        DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file), FILE_BUFFER));
        try {
            return new StripPngReader(in);
        } catch (EOFException e) {
            in.close();
            throw new Unsupported("cut short");
        } catch (IOException | RuntimeException e) {
            in.close();
            throw e;
        }
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public boolean hasAlpha() {
        return channels == 4;
    }

    /** Rows read so far that used each filter type (none, sub, up, average, Paeth); for tests. */
    public long[] filterCounts() {
        return filterCounts.clone();
    }

    /**
     * The next {@code rows} rows as getRGB's ARGB values, row after row from the start of {@code out}. After the last row
     * the rest of the file is checked, so damage anywhere in it throws Unsupported before the last strip is returned.
     */
    public void readRows(int[] out, int rows) throws IOException {
        if (rows > height - rowsRead) throw new IllegalArgumentException("past the last row");
        try {
            for (int r = 0; r < rows; r++) {
                inflateFully(one, 1);
                inflateFully(current, current.length);
                unfilter(one[0] & 0xFF);
                toArgb(out, r * width);
                byte[] done = previous;
                previous = current;
                current = done;
                rowsRead++;
            }
            if (rowsRead == height) checkEnd();
        } catch (EOFException e) {
            throw new Unsupported("cut short");
        }
    }

    private void unfilter(int filter) throws Unsupported {
        if (filter >= FILTERS) throw new Unsupported("filter type " + filter);
        filterCounts[filter]++;
        byte[] cur = current, up = previous;
        int bpp = channels, n = cur.length;
        switch (filter) {
            case 1 -> {
                for (int i = bpp; i < n; i++) cur[i] += cur[i - bpp];
            }
            case 2 -> {
                for (int i = 0; i < n; i++) cur[i] += up[i];
            }
            case 3 -> {
                for (int i = 0; i < n; i++) {
                    int left = i >= bpp ? cur[i - bpp] & 0xFF : 0;
                    cur[i] += (byte) ((left + (up[i] & 0xFF)) >>> 1);
                }
            }
            case 4 -> {
                for (int i = 0; i < n; i++) {
                    int a = i >= bpp ? cur[i - bpp] & 0xFF : 0, b = up[i] & 0xFF, c = i >= bpp ? up[i - bpp] & 0xFF : 0;
                    cur[i] += (byte) paeth(a, b, c);
                }
            }
            default -> {
            }
        }
    }

    private static int paeth(int a, int b, int c) {
        int p = a + b - c, pa = Math.abs(p - a), pb = Math.abs(p - b), pc = Math.abs(p - c);
        if (pa <= pb && pa <= pc) return a;
        return pb <= pc ? b : c;
    }

    private void toArgb(int[] out, int at) {
        byte[] row = current;
        if (channels == 3) {
            for (int x = 0, i = 0; x < width; x++, i += 3)
                out[at + x] = 0xFF000000 | (row[i] & 0xFF) << 16 | (row[i + 1] & 0xFF) << 8 | (row[i + 2] & 0xFF);
        } else {
            for (int x = 0, i = 0; x < width; x++, i += 4)
                out[at + x] = (row[i + 3] & 0xFF) << 24 | (row[i] & 0xFF) << 16 | (row[i + 1] & 0xFF) << 8 | (row[i + 2] & 0xFF);
        }
    }

    private void inflateFully(byte[] into, int length) throws IOException {
        int off = 0;
        while (off < length) {
            int n = inflate(into, off, length - off);
            if (n > 0) {
                off += n;
            } else if (inflater.finished()) {
                throw new Unsupported("image data shorter than the header says");
            } else if (!inflater.needsInput()) {
                throw new Unsupported("preset dictionary or stalled image data");
            } else if (!feed()) {
                throw new Unsupported("image data cut short");
            }
        }
    }

    private int inflate(byte[] into, int off, int length) throws Unsupported {
        try {
            return inflater.inflate(into, off, length);
        } catch (DataFormatException e) {
            throw new Unsupported("bad image data: " + e.getMessage());
        }
    }

    // the next compressed bytes to the inflater, across IDAT chunks; false once the image data has ended
    private boolean feed() throws IOException {
        while (chunkLeft == 0) {
            if (imageDataEnded) return false;
            if (!nextImageChunk()) return false;
        }
        int n = Math.min(chunkLeft, input.length);
        readChunkBytes(input, n);
        chunkLeft -= n;
        inflater.setInput(input, 0, n);
        return true;
    }

    // ends the IDAT being read, if any, and starts the next; false (and the image data ended) at any other chunk after
    // the image data. Before it, only harmless chunks may come.
    private boolean nextImageChunk() throws IOException {
        if (inImageData) endChunk();
        while (true) {
            int length = in.readInt();
            int type = startChunk();
            if (length < 0) throw new Unsupported("bad chunk length");
            if (type == IDAT) {
                inImageData = true;
                chunkLeft = length;
                return true;
            }
            if (inImageData) {
                pendingType = type;
                pendingLength = length;
                imageDataEnded = true;
                return false;
            }
            if (!harmless(type)) throw new Unsupported("chunk " + chunkName(type));
            skipChunk(length);
            endChunk();
        }
    }

    // after the last row: the zlib stream ends exactly here, and only harmless chunks then IEND follow
    private void checkEnd() throws IOException {
        int n = inflate(one, 0, 1);
        while (n == 0 && !inflater.finished()) {
            if (!inflater.needsInput() || !feed()) throw new Unsupported("image data ends without its end mark");
            n = inflate(one, 0, 1);
        }
        if (n > 0 || inflater.getRemaining() > 0 || chunkLeft > 0) throw new Unsupported("image data longer than the header says");
        if (!imageDataEnded) {
            endChunk();
            int length = in.readInt();
            pendingType = startChunk();
            pendingLength = length;
            imageDataEnded = true;
        }
        while (pendingType != IEND) {
            if (pendingType == IDAT || !harmless(pendingType) || pendingLength < 0) throw new Unsupported("chunk " + chunkName(pendingType) + " after the image data");
            skipChunk(pendingLength);
            endChunk();
            pendingLength = in.readInt();
            pendingType = startChunk();
        }
        if (pendingLength != 0) throw new Unsupported("bad end chunk");
        endChunk();
        if (in.read() != -1) throw new Unsupported("data after the end chunk");
    }

    private static boolean harmless(int type) {
        for (int t : HARMLESS) if (t == type) return true;
        return false;
    }

    private int startChunk() throws IOException {
        int type = in.readInt();
        crc.reset();
        crc.update(type >>> 24);
        crc.update(type >>> 16);
        crc.update(type >>> 8);
        crc.update(type);
        return type;
    }

    private void readChunkBytes(byte[] into, int length) throws IOException {
        in.readFully(into, 0, length);
        crc.update(into, 0, length);
    }

    private void skipChunk(int length) throws IOException {
        if (length < 0) throw new Unsupported("bad chunk length");
        for (int left = length; left > 0; ) {
            int n = Math.min(left, input.length);
            readChunkBytes(input, n);
            left -= n;
        }
    }

    private void endChunk() throws IOException {
        if (in.readInt() != (int) crc.getValue()) throw new Unsupported("bad CRC");
    }

    private static int readInt(byte[] b, int at) {
        return (b[at] & 0xFF) << 24 | (b[at + 1] & 0xFF) << 16 | (b[at + 2] & 0xFF) << 8 | (b[at + 3] & 0xFF);
    }

    private static String chunkName(int type) {
        return new String(new char[]{(char) (type >>> 24 & 0xFF), (char) (type >>> 16 & 0xFF), (char) (type >>> 8 & 0xFF), (char) (type & 0xFF)});
    }

    @Override
    public void close() throws IOException {
        inflater.end();
        in.close();
    }
}

package net.sevenstars.middleearth.perf;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * Chunk compression that never holds the garbage collector's JNI lock. java.util.zip pins heap arrays in a JNI
 * critical region for every native call, and with several saver threads compressing at once the collector keeps
 * waiting on them; under memory pressure a large allocation elsewhere then gives up with an OutOfMemoryError. Direct
 * buffers are passed to zlib by address instead, so nothing is pinned. The zlib stream is the same one
 * DeflaterOutputStream writes (default level and strategy, zlib header), so region files read exactly as before.
 * Each thread keeps one deflater, one inflater and two direct buffers, reused for every chunk and released on server stop.
 */
public final class DirectZlib {
    private static final int SLICE = 64 * 1024;
    // a staging array grown past this for one huge chunk is dropped after use rather than kept for every later chunk
    private static final int KEEP_STAGING_BYTES = 4 * 1024 * 1024;

    private static final Set<State> ALL = ConcurrentHashMap.newKeySet();
    private static final ThreadLocal<State> LOCAL = new ThreadLocal<>();

    private DirectZlib() {
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> releaseAll());
    }

    /**
     * The chunk as a region file stores it: 4-byte length, the format id, then the zlib stream of the NBT. The id is
     * vanilla's DEFLATE id, which the caller passes in.
     */
    public static byte[] deflateChunk(NbtCompound nbt, int formatId) throws IOException {
        return deflateChunkSized(nbt, formatId).bytes();
    }

    /** The chunk's stored bytes (as deflateChunk) and the size of its uncompressed NBT. */
    public record Deflated(byte[] bytes, int rawSize) {
    }

    /** As deflateChunk, also giving the size of the uncompressed NBT. */
    public static Deflated deflateChunkSized(NbtCompound nbt, int formatId) throws IOException {
        while (true) {
            State s = state();
            synchronized (s) {
                // released by a server stop between state() and the lock: take a fresh one
                if (s.closed) continue;
                return deflateLocked(s, nbt, formatId);
            }
        }
    }

    private static Deflated deflateLocked(State s, NbtCompound nbt, int formatId) throws IOException {
        s.staging.reset();
        NbtIo.writeCompound(nbt, s.stagingData);
        int raw = s.staging.size();
        byte[] out = s.deflate(s.staging.array(), raw, 5);
        int length = s.resultSize - 4;
        out[0] = (byte) (length >>> 24);
        out[1] = (byte) (length >>> 16);
        out[2] = (byte) (length >>> 8);
        out[3] = (byte) length;
        out[4] = (byte) formatId;
        s.trimStaging();
        return new Deflated(out, raw);
    }

    /** The zlib stream in src[off, off + len) inflated. */
    public static byte[] inflate(byte[] src, int off, int len) throws IOException {
        while (true) {
            State s = state();
            synchronized (s) {
                if (s.closed) continue;
                byte[] out = s.inflate(src, off, len);
                s.trimStaging();
                return out;
            }
        }
    }

    private static State state() {
        State s = LOCAL.get();
        if (s == null || s.closed) {
            s = new State();
            ALL.add(s);
            LOCAL.set(s);
        }
        return s;
    }

    /** Ends every thread's deflater and inflater (the server-stop hook); a later call on any thread starts afresh. */
    public static void releaseAll() {
        for (State s : ALL) {
            synchronized (s) {
                s.close();
            }
        }
        ALL.clear();
    }

    private static final class State {
        final Deflater deflater = new Deflater();
        final Inflater inflater = new Inflater();
        final ByteBuffer in = ByteBuffer.allocateDirect(SLICE), out = ByteBuffer.allocateDirect(SLICE);
        final Staging staging = new Staging();
        final DataOutputStream stagingData = new DataOutputStream(staging);
        byte[] result = new byte[SLICE];
        int resultSize;
        boolean closed;

        // compresses src[0, len) into a new array that starts with `header` bytes left free
        byte[] deflate(byte[] src, int len, int header) {
            deflater.reset();
            resultSize = header;
            int fed = 0;
            while (fed < len) {
                int n = Math.min(SLICE, len - fed);
                in.clear();
                in.put(src, fed, n).flip();
                fed += n;
                deflater.setInput(in);
                while (!deflater.needsInput()) drainDeflater();
            }
            deflater.finish();
            while (!deflater.finished()) drainDeflater();
            return Arrays.copyOf(result, resultSize);
        }

        private void drainDeflater() {
            out.clear();
            deflater.deflate(out);
            out.flip();
            append(out);
        }

        byte[] inflate(byte[] src, int off, int len) throws IOException {
            inflater.reset();
            resultSize = 0;
            int fed = 0;
            try {
                while (!inflater.finished()) {
                    if (inflater.needsInput()) {
                        if (fed >= len) throw new IOException("zlib stream ends early");
                        int n = Math.min(SLICE, len - fed);
                        in.clear();
                        in.put(src, off + fed, n).flip();
                        fed += n;
                        inflater.setInput(in);
                    }
                    out.clear();
                    int produced = inflater.inflate(out);
                    out.flip();
                    append(out);
                    if (produced == 0 && inflater.needsDictionary()) throw new IOException("zlib stream needs a dictionary");
                }
            } catch (DataFormatException e) {
                throw new IOException("bad zlib stream", e);
            }
            return Arrays.copyOf(result, resultSize);
        }

        private void append(ByteBuffer from) {
            int n = from.remaining();
            if (resultSize + n > result.length) result = Arrays.copyOf(result, Math.max(result.length * 2, resultSize + n));
            from.get(result, resultSize, n);
            resultSize += n;
        }

        void trimStaging() {
            if (staging.capacity() > KEEP_STAGING_BYTES) staging.shrink();
            if (result.length > KEEP_STAGING_BYTES) result = new byte[SLICE];
        }

        void close() {
            closed = true;
            deflater.end();
            inflater.end();
        }
    }

    // a ByteArrayOutputStream whose array is read in place
    private static final class Staging extends ByteArrayOutputStream {
        Staging() {
            super(SLICE);
        }

        byte[] array() {
            return buf;
        }

        int capacity() {
            return buf.length;
        }

        void shrink() {
            buf = new byte[SLICE];
            count = 0;
        }
    }
}

package net.sevenstars.middleearth.perf;

import com.google.common.collect.MapMaker;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.storage.ChunkCompressionFormat;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.concurrent.ConcurrentMap;

/**
 * Vanilla encodes and compresses every chunk on the world's one disk thread, which can't keep up with parallel
 * generation. Chunks are compressed here on the saver threads instead, keyed by the exact save data they came from,
 * and the disk thread only writes the finished bytes (see RegionStorageWriteMixin). Bytes are laid out as a region
 * file expects them: length, compression id, data. The default DEFLATE format goes through DirectZlib, which keeps
 * compression out of the garbage collector's JNI lock; other formats use vanilla's streams.
 *
 * A chunk stays here from encoding until the disk thread writes it, so these entries are the save data in flight.
 * Their size (compressed bytes plus the uncompressed NBT the disk queue still holds) is summed every few ticks; past
 * the budget the chunk manager treats the disk as behind, which pauses unloads and closes generation lanes (it never
 * blocks the server thread). -Dmiddleearth.saveBytesBudgetMb=N (default 3% of the heap).
 */
public final class PrecompressedChunks {
    private static final ConcurrentMap<NbtCompound, Encoded> BYTES = new MapMaker().weakKeys().makeMap();
    private static final long BUDGET_BYTES = budget(PerfSettings.number("saveBytesBudgetMb", -1));
    private static final int BUDGET_HEAP_PERCENT = 3;
    private static volatile long pendingBytes;

    private record Encoded(byte[] bytes, int rawSize) {
    }

    private PrecompressedChunks() {
    }

    public static void encode(NbtCompound nbt) {
        ChunkCompressionFormat format = ChunkCompressionFormat.getCurrentFormat();
        if (format == ChunkCompressionFormat.DEFLATE) {
            try {
                DirectZlib.Deflated d = DirectZlib.deflateChunkSized(nbt, format.getId());
                BYTES.put(nbt, new Encoded(d.bytes(), d.rawSize()));
            } catch (IOException e) {
                return; // the disk thread will encode it the vanilla way
            }
            return;
        }
        Buffer out = STAGING.get();
        out.reset();
        out.write(0);
        out.write(0);
        out.write(0);
        out.write(0);
        out.write(format.getId());
        try (DataOutputStream data = new DataOutputStream(format.wrap(out))) {
            NbtIo.writeCompound(nbt, data);
        } catch (IOException e) {
            return; // the disk thread will encode it the vanilla way
        }
        byte[] bytes = out.toByteArray();
        out.trim();
        int length = bytes.length - 4;
        bytes[0] = (byte) (length >>> 24);
        bytes[1] = (byte) (length >>> 16);
        bytes[2] = (byte) (length >>> 8);
        bytes[3] = (byte) length;
        BYTES.put(nbt, new Encoded(bytes, 0));
    }

    public static byte[] take(NbtCompound nbt) {
        Encoded e = BYTES.remove(nbt);
        return e == null ? null : e.bytes();
    }

    /** Re-sums the save data in flight; from the server thread every few ticks (entries for superseded saves drop out with their NBT). */
    public static void refreshPending() {
        long sum = 0;
        for (Encoded e : BYTES.values()) sum += e.bytes().length + (long) e.rawSize();
        pendingBytes = sum;
    }

    /** The save data in flight at the last refresh, in bytes. */
    public static long pendingBytes() {
        return pendingBytes;
    }

    /** True while the save data in flight is over its budget. */
    public static boolean overBudget() {
        return pendingBytes > BUDGET_BYTES;
    }

    private static long budget(int megabytes) {
        if (megabytes > 0) return (long) megabytes << 20;
        return Runtime.getRuntime().maxMemory() / 100 * BUDGET_HEAP_PERCENT;
    }

    // one staging buffer per saver thread for the formats DirectZlib doesn't cover; an outsized one is let go
    private static final ThreadLocal<Buffer> STAGING = ThreadLocal.withInitial(Buffer::new);
    private static final int STAGING_BYTES = 16384;
    private static final int STAGING_KEEP_BYTES = 1 << 20;

    private static final class Buffer extends ByteArrayOutputStream {
        Buffer() {
            super(STAGING_BYTES);
        }

        void trim() {
            if (buf.length > STAGING_KEEP_BYTES) buf = new byte[STAGING_BYTES];
        }
    }
}

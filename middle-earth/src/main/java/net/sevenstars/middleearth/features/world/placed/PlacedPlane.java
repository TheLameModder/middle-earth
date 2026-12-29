package net.sevenstars.middleearth.features.world.placed;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Arrays;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.LongStream;

/**
 * One flag per block of a 16x16x16 chunk section, kept small: a sorted list of packed positions while there are few,
 * a 4096-bit set once there are many. Both forms top out at 512 bytes. Not thread-safe; the server thread owns it.
 */
public final class PlacedPlane {
    public static final int BLOCKS = 4096;
    /** Above this many entries the list becomes a bitset; at 256 shorts both forms are 512 bytes. */
    static final int TO_DENSE = 256;
    /** At or below this many entries a bitset goes back to a list, well under the switch so it doesn't flip. */
    static final int TO_SPARSE = 128;
    private static final int WORDS = BLOCKS / Long.SIZE;

    /** A list saves as "s", two packed positions per int; a bitset saves as "d", its 64 words. */
    public static final Codec<PlacedPlane> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.INT_STREAM.optionalFieldOf("s").forGetter(p -> p.bits == null ? Optional.of(IntStream.of(p.pairs())) : Optional.empty()),
        Codec.LONG_STREAM.optionalFieldOf("d").forGetter(p -> p.bits != null ? Optional.of(LongStream.of(p.bits)) : Optional.empty())
    ).apply(i, (sparse, dense) -> dense.map(words -> fromWords(words.toArray()))
        .orElseGet(() -> sparse.map(ints -> fromPairs(ints.toArray())).orElseGet(PlacedPlane::new))));

    private short[] list = new short[8];
    private long[] bits;
    private int count;

    /** The packed in-section index of a block position, from its low four bits on each axis. */
    public static int index(int x, int y, int z) {
        return (y & 15) << 8 | (z & 15) << 4 | (x & 15);
    }

    public boolean get(int index) {
        if (bits != null) return (bits[index >>> 6] & 1L << index) != 0;
        return Arrays.binarySearch(list, 0, count, (short) index) >= 0;
    }

    /** Sets the flag; true if it was clear. */
    public boolean set(int index) {
        if (bits != null) {
            long mask = 1L << index;
            if ((bits[index >>> 6] & mask) != 0) return false;
            bits[index >>> 6] |= mask;
            count++;
            return true;
        }
        int at = Arrays.binarySearch(list, 0, count, (short) index);
        if (at >= 0) return false;
        insert(-at - 1, (short) index);
        if (count > TO_DENSE) toDense();
        return true;
    }

    /** Clears the flag; true if it was set. */
    public boolean clear(int index) {
        if (bits != null) {
            long mask = 1L << index;
            if ((bits[index >>> 6] & mask) == 0) return false;
            bits[index >>> 6] &= ~mask;
            if (--count <= TO_SPARSE) toSparse();
            return true;
        }
        int at = Arrays.binarySearch(list, 0, count, (short) index);
        if (at < 0) return false;
        System.arraycopy(list, at + 1, list, at, count - at - 1);
        count--;
        return true;
    }

    public int size() {
        return count;
    }

    public boolean isEmpty() {
        return count == 0;
    }

    public boolean isDense() {
        return bits != null;
    }

    /** Bytes the flags take in memory, not counting the object itself. */
    public int bytes() {
        return bits != null ? WORDS * Long.BYTES : list.length * Short.BYTES;
    }

    private void insert(int at, short value) {
        if (count == list.length) list = Arrays.copyOf(list, Math.min(TO_DENSE + 1, list.length * 2));
        System.arraycopy(list, at, list, at + 1, count - at);
        list[at] = value;
        count++;
    }

    private void toDense() {
        long[] words = new long[WORDS];
        for (int i = 0; i < count; i++) words[list[i] >>> 6] |= 1L << list[i];
        bits = words;
        list = null;
    }

    private void toSparse() {
        short[] shorts = new short[Math.max(8, count)];
        int n = 0;
        for (int word = 0; word < WORDS; word++) {
            long w = bits[word];
            while (w != 0) {
                shorts[n++] = (short) (word << 6 | Long.numberOfTrailingZeros(w));
                w &= w - 1;
            }
        }
        list = shorts;
        bits = null;
    }

    private int[] pairs() {
        int[] out = new int[(count + 1) / 2];
        for (int i = 0; i < count; i++) {
            if ((i & 1) == 0) out[i >> 1] = list[i] + 1;
            else out[i >> 1] |= (list[i] + 1) << 16;
        }
        return out;
    }

    /** Each int holds two positions plus one, so a zero half marks the unused end of an odd-length list. */
    private static PlacedPlane fromPairs(int[] pairs) {
        PlacedPlane plane = new PlacedPlane();
        for (int pair : pairs) {
            addPacked(plane, (pair & 0xFFFF) - 1);
            addPacked(plane, (pair >>> 16) - 1);
        }
        return plane;
    }

    private static void addPacked(PlacedPlane plane, int index) {
        if (index >= 0 && index < BLOCKS) plane.set(index);
    }

    private static PlacedPlane fromWords(long[] words) {
        PlacedPlane plane = new PlacedPlane();
        if (words.length != WORDS) return plane;
        plane.bits = words.clone();
        for (long w : words) plane.count += Long.bitCount(w);
        plane.list = null;
        if (plane.count <= TO_SPARSE) plane.toSparse();
        return plane;
    }
}

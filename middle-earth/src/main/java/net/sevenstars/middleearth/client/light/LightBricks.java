package net.sevenstars.middleearth.client.light;

import org.jspecify.annotations.Nullable;

import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Light handed from the client light thread to the render engine's brick atlas. The
 * render thread drains it once a frame within its upload budget; nothing here is ever changed after it is queued.
 * <p>
 * A brick is one section plus a one-block rim, 18x18x18 texels indexed (z * 18 + y) * 18 + x (GL's own order for a 3D texture), starting one block below
 * and west and north of the section's corner. Each texel is RGBA4 as GL_UNSIGNED_SHORT_4_4_4_4: red, green and blue
 * block light in the top three nibbles, sky light in the low one. The brightest of red, green and blue always equals
 * vanilla's block light there. Solid texels hold the brightest of their open neighbours, so filtering doesn't darken
 * edges.
 */
public final class LightBricks {
    public static final int SIDE = 18;
    public static final int TEXELS = SIDE * SIDE * SIDE;

    public sealed interface Update permits Brick, Constant, DropColumn {
    }

    /** A section whose light varies. */
    public record Brick(long sectionPos, short[] texels) implements Update {
    }

    /** A section, rim included, holding one value throughout (open sky, or dark): no brick needed. */
    public record Constant(long sectionPos, short value) implements Update {
    }

    /** A chunk column left the world; free every brick in it. */
    public record DropColumn(int chunkX, int chunkZ) implements Update {
    }

    private static final ConcurrentLinkedQueue<Update> QUEUE = new ConcurrentLinkedQueue<>();
    private static volatile boolean rebuildAll;

    private LightBricks() {
    }

    public static @Nullable Update poll() {
        return QUEUE.poll();
    }

    /** Asks for every loaded section again, e.g. after the atlas was created or the light path turned on. */
    public static void requestAll() {
        QUEUE.clear();
        rebuildAll = true;
    }

    static boolean takeRebuildAll() {
        if (!rebuildAll) return false;
        rebuildAll = false;
        return true;
    }

    static void publish(Update update) {
        QUEUE.add(update);
    }

    public static short pack(int red, int green, int blue, int sky) {
        return (short) (red << 12 | green << 8 | blue << 4 | sky);
    }

    /** The texel at (x, y, z) inside a brick, each 0 to SIDE - 1; x runs fastest, then y, then z, as in a GL 3D texture. */
    public static int index(int x, int y, int z) {
        return (z * SIDE + y) * SIDE + x;
    }

    /** A copy of the brick where solid texels (0) hold the brightest of their open neighbours, nibble by nibble. */
    public static short[] dilate(short[] in) {
        short[] out = in.clone();
        for (int z = 0; z < SIDE; z++)
            for (int y = 0; y < SIDE; y++)
                for (int x = 0; x < SIDE; x++) {
                    int i = index(x, y, z);
                    if (in[i] == 0) out[i] = (short) brightestNeighbour(in, x, y, z);
                }
        return out;
    }

    private static int brightestNeighbour(short[] in, int x, int y, int z) {
        int max = 0;
        if (x > 0) max = nibbleMax(max, in[index(x - 1, y, z)]);
        if (x < SIDE - 1) max = nibbleMax(max, in[index(x + 1, y, z)]);
        if (y > 0) max = nibbleMax(max, in[index(x, y - 1, z)]);
        if (y < SIDE - 1) max = nibbleMax(max, in[index(x, y + 1, z)]);
        if (z > 0) max = nibbleMax(max, in[index(x, y, z - 1)]);
        if (z < SIDE - 1) max = nibbleMax(max, in[index(x, y, z + 1)]);
        return max;
    }

    private static int nibbleMax(int a, int b) {
        int out = 0;
        for (int shift = 0; shift < 16; shift += 4) out |= Math.max(a >> shift & 15, b >> shift & 15) << shift;
        return out;
    }
}

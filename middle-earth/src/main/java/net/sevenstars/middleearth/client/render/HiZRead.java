package net.sevenstars.middleearth.client.render;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.nio.ByteOrder;

/**
 * Unpacks a Hi-Z readback once it has been copied off the mapped buffer in one go: each row holds the farthest depths
 * then the nearest, as floats in the buffer's byte order. Reading from a heap copy instead of float by float from the
 * mapping keeps the reads off memory the driver may leave uncached; the values are the same bits either way.
 */
public final class HiZRead {
    /** A depth outside 0..1, or a nearest past its farthest: the image is not what it should be. */
    public static final int INVALID = -1;
    /** Valid, but nothing drawn. */
    public static final int EMPTY = 0;
    public static final int READY = 1;

    private static final VarHandle LITTLE = MethodHandles.byteArrayViewVarHandle(float[].class, ByteOrder.LITTLE_ENDIAN);
    private static final VarHandle BIG = MethodHandles.byteArrayViewVarHandle(float[].class, ByteOrder.BIG_ENDIAN);

    private HiZRead() {
    }

    /** Fills far and near (w x h each) from raw rows of 2w floats; stops at the first invalid depth. */
    public static int unpack(byte[] raw, ByteOrder order, int w, int h, float[] far, float[] near) {
        VarHandle floats = order == ByteOrder.BIG_ENDIAN ? BIG : LITTLE;
        boolean any = false;
        for (int y = 0; y < h; y++) {
            int row = y * w * 2;
            for (int x = 0; x < w; x++) {
                float f = (float) floats.get(raw, (row + x) * 4);
                float n = (float) floats.get(raw, (row + w + x) * 4);
                if (!(f >= 0f && f <= 1f && n >= 0f && n <= f)) return INVALID;
                far[y * w + x] = f;
                near[y * w + x] = n;
                any |= f > 0f;
            }
        }
        return any ? READY : EMPTY;
    }
}

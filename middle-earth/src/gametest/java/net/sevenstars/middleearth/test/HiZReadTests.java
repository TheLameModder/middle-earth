package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.test.TestContext;
import net.sevenstars.middleearth.client.render.HiZRead;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Random;

/**
 * The Hi-Z unpack from a heap copy gives the same depths, the same verdict and stops at the same place as reading each
 * float from the buffer with getInt, in either byte order, for good images, empty ones and broken ones.
 */
public class HiZReadTests {
    private static final int W = 32, H = 18;

    @GameTest
    public void goodImagesMatchInBothOrders(TestContext context) {
        Random random = new Random(42);
        for (ByteOrder order : new ByteOrder[]{ByteOrder.LITTLE_ENDIAN, ByteOrder.BIG_ENDIAN}) {
            for (int round = 0; round < 20; round++) {
                byte[] raw = image(random, order);
                context.assertTrue(HiZRead.unpack(raw, order, W, H, new float[W * H], new float[W * H]) == HiZRead.READY, "a good image should be ready");
                compare(context, raw, order, "good image, " + order + ", round " + round);
            }
        }
        context.complete();
    }

    @GameTest
    public void brokenImagesAreRejectedAlike(TestContext context) {
        Random random = new Random(7);
        float[] bad = {Float.NaN, -0.25f, 1.5f, Float.POSITIVE_INFINITY};
        for (ByteOrder order : new ByteOrder[]{ByteOrder.LITTLE_ENDIAN, ByteOrder.BIG_ENDIAN}) {
            for (float value : bad) {
                byte[] raw = broken(random, order, value);
                context.assertTrue(HiZRead.unpack(raw, order, W, H, new float[W * H], new float[W * H]) == HiZRead.INVALID, "should reject " + value);
                compare(context, raw, order, "broken image (" + value + "), " + order);
            }
            // a nearest depth past its farthest
            byte[] raw = image(random, order);
            ByteBuffer b = ByteBuffer.wrap(raw).order(order);
            int at = 5 * W * 2 + 3;
            b.putFloat(at * 4, 0.2f);
            b.putFloat((at + W) * 4, 0.6f);
            compare(context, raw, order, "near past far, " + order);
        }
        context.complete();
    }

    @GameTest
    public void anEmptyImageIsEmpty(TestContext context) {
        byte[] raw = new byte[W * 2 * H * 4];
        float[] far = new float[W * H], near = new float[W * H];
        context.assertTrue(HiZRead.unpack(raw, ByteOrder.LITTLE_ENDIAN, W, H, far, near) == HiZRead.EMPTY, "all-zero image should be empty");
        compare(context, raw, ByteOrder.BIG_ENDIAN, "empty image");
        context.complete();
    }

    // random valid depths
    private static byte[] image(Random random, ByteOrder order) {
        ByteBuffer b = ByteBuffer.allocate(W * 2 * H * 4).order(order);
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                float far = random.nextFloat(), near = far * random.nextFloat();
                b.putFloat((y * W * 2 + x) * 4, far);
                b.putFloat((y * W * 2 + W + x) * 4, near);
            }
        }
        return b.array();
    }

    // a valid image with one random far or near depth set to the given value
    private static byte[] broken(Random random, ByteOrder order, float value) {
        byte[] raw = image(random, order);
        int y = random.nextInt(H), x = random.nextInt(W), half = random.nextBoolean() ? 0 : W;
        ByteBuffer.wrap(raw).order(order).putFloat((y * W * 2 + half + x) * 4, value);
        return raw;
    }

    private static void compare(TestContext context, byte[] raw, ByteOrder order, String what) {
        float[] far = new float[W * H], near = new float[W * H], oldFar = new float[W * H], oldNear = new float[W * H];
        int got = HiZRead.unpack(raw, order, W, H, far, near);
        int want = byGetInt(raw, order, oldFar, oldNear);
        context.assertTrue(got == want, what + ": verdict " + got + ", the getInt read gives " + want);
        for (int i = 0; i < W * H; i++) {
            context.assertTrue(Float.floatToRawIntBits(far[i]) == Float.floatToRawIntBits(oldFar[i]), what + ": far differs at " + i);
            context.assertTrue(Float.floatToRawIntBits(near[i]) == Float.floatToRawIntBits(oldNear[i]), what + ": near differs at " + i);
        }
    }

    // the read as it was: a float at a time from the buffer
    private static int byGetInt(byte[] raw, ByteOrder order, float[] far, float[] near) {
        ByteBuffer data = ByteBuffer.wrap(raw).order(order);
        boolean any = false;
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                int row = y * W * 2;
                float f = Float.intBitsToFloat(data.getInt((row + x) * 4));
                float n = Float.intBitsToFloat(data.getInt((row + W + x) * 4));
                if (!(f >= 0f && f <= 1f && n >= 0f && n <= f)) return HiZRead.INVALID;
                far[y * W + x] = f;
                near[y * W + x] = n;
                any |= f > 0f;
            }
        }
        return any ? HiZRead.READY : HiZRead.EMPTY;
    }
}

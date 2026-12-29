package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.test.TestContext;
import net.sevenstars.middleearth.client.clouds.CloudFloor;

import java.util.Random;

/**
 * The cloud floor never stands above a cloud. A reference of the shader's height gates (main layer and shelf, the
 * Reek, mist, caps, lee banners and slope belts) is read the way the GPU reads the map, bilinear from the bytes, at
 * points anywhere along a short ray, in the worst weather and any wind; the floor read once at the ray's start must
 * stay at or under every one of them.
 */
public class CloudFloorTests {
    private static final int SIZE = 48;
    private static final float TEXEL = 128;
    private static final float WORST_RAIN = 1.99f;

    @GameTest
    public void floorNeverStandsAboveACloud(TestContext context) {
        Random random = new Random(1234);
        for (int map = 0; map < 6; map++) {
            Channels c = Channels.random(random);
            float[][] floor = c.floor();
            for (int ray = 0; ray < 4000; ray++) {
                float ou = 6 + random.nextFloat() * (SIZE - 12), ov = 6 + random.nextFloat() * (SIZE - 12);
                int at = (int) Math.floor(ov) * SIZE + (int) Math.floor(ou);
                float mainCaps = Math.min(CloudFloor.decode(floor[0][at]), CloudFloor.decode(floor[2][at]));
                float mist = CloudFloor.decode(floor[1][at]);
                double angle = random.nextDouble() * Math.PI * 2;
                float reach = random.nextFloat() * (CloudFloor.REACH + 1) / TEXEL;
                float pu = ou + (float) Math.cos(angle) * reach, pv = ov + (float) Math.sin(angle) * reach;
                float wind = random.nextFloat() * (float) Math.PI * 2;
                float lowest = c.lowestMainOrCaps(pu, pv, wind, random);
                context.assertTrue(mainCaps <= lowest, "floor " + mainCaps + " above a cloud at " + lowest + " (map " + map + ", ray " + ray + ")");
                float lowestMist = c.lowestMist(pu, pv);
                context.assertTrue(mist <= lowestMist, "mist floor " + mist + " above mist at " + lowestMist + " (map " + map + ", ray " + ray + ")");
            }
        }
        context.complete();
    }

    @GameTest
    public void heightsRoundDownToTheirStep(TestContext context) {
        Channels c = Channels.flat(0.1f, 0.4f);
        float[][] floor = c.floor();
        // what the shader reads: the bytes, back to heights, less the worst rain and the shelf
        float exact = CloudFloor.toByte(0.1f) / 255f * 1024 + 250 + CloudFloor.toByte(0.4f) / 255f * 100 - 40 - 90;
        float stored = CloudFloor.decode(floor[0][SIZE * SIZE / 2]);
        context.assertTrue(stored <= exact && stored > exact - CloudFloor.STEP, "stored " + stored + " for " + exact);
        context.complete();
    }

    @GameTest
    public void floorUnderZeroKeepsItsHeight(TestContext context) {
        Channels c = Channels.flat(0.1f, 0.4f);
        c.reekDensity[SIZE * SIZE / 2] = 1;
        float stored = CloudFloor.decode(c.floor()[0][SIZE * SIZE / 2]);
        // the Reek's base at 0, less the worst rain and the shelf
        context.assertTrue(stored <= -130 && stored > -130 - CloudFloor.STEP, "stored " + stored + " for -130");
        context.complete();
    }

    @GameTest
    public void noMistOrCapsLeavesTheirFloorsEmpty(TestContext context) {
        float[][] floor = Channels.flat(0.1f, 0.4f).floor();
        float none = CloudFloor.NONE * CloudFloor.STEP + CloudFloor.BOTTOM;
        for (int i = 0; i < SIZE * SIZE; i++) {
            context.assertTrue(CloudFloor.decode(floor[1][i]) == none, "mist floor set with no mist");
            context.assertTrue(CloudFloor.decode(floor[2][i]) == none, "caps floor set with no caps");
        }
        context.complete();
    }

    private record Channels(float[] baseSmooth, float[] baseOffset, float[] reekDensity, float[] reekBase,
                            float[] valleyFloor, float[] mist, float[] caps, float[] summit) {
        static Channels random(Random r) {
            Channels c = empty();
            boolean someMist = r.nextBoolean(), someCaps = r.nextBoolean(), someReek = r.nextBoolean();
            for (int i = 0; i < SIZE * SIZE; i++) {
                c.baseSmooth[i] = r.nextFloat() * 0.5f;
                c.baseOffset[i] = r.nextFloat();
                c.valleyFloor[i] = r.nextFloat() * 0.6f;
                c.summit[i] = c.valleyFloor[i] + r.nextFloat() * 0.4f;
                if (someMist && r.nextInt(3) == 0) c.mist[i] = r.nextFloat();
                if (someCaps && r.nextInt(3) == 0) c.caps[i] = r.nextFloat();
                if (someReek && r.nextInt(4) == 0) {
                    c.reekDensity[i] = r.nextFloat();
                    c.reekBase[i] = r.nextFloat() * 0.6f;
                }
            }
            return c;
        }

        static Channels flat(float base, float offset) {
            Channels c = empty();
            java.util.Arrays.fill(c.baseSmooth, base);
            java.util.Arrays.fill(c.baseOffset, offset);
            return c;
        }

        private static Channels empty() {
            int n = SIZE * SIZE;
            return new Channels(new float[n], new float[n], new float[n], new float[n], new float[n], new float[n], new float[n], new float[n]);
        }

        float[][] floor() {
            return CloudFloor.build(SIZE, baseSmooth, baseOffset, reekDensity, reekBase, valleyFloor, mist, caps, summit);
        }

        // the lowest height the main layer, its shelf, the caps, banners or belts can show at a point
        float lowestMainOrCaps(float u, float v, float wind, Random r) {
            float base = read(baseSmooth, u, v) * 1024 + 250 + read(baseOffset, u, v) * 100 - WORST_RAIN * 20;
            float rk = read(reekDensity, u, v);
            if (rk > 0.002f) {
                float k = smoothstep(0, 0.3f, rk);
                base = base + (read(reekBase, u, v) * 1280 - base) * k;
            }
            float lowest = base - 90;
            if (read(caps, u, v) <= 0) return lowest;
            float top = read(summit, u, v) * 1024, floorY = read(valleyFloor, u, v) * 1024;
            if (top > 250) lowest = Math.min(lowest, top - 130);
            if (top - floorY > 150) lowest = Math.min(lowest, Math.max(290, Math.min(470, (floorY + top) / 2)) - 35);
            for (int k = 1; k <= 2; k++) {
                // upwind, plus the march's snap of a point to its column (up to 16 blocks)
                float du = (float) Math.cos(wind) * 180 * k + (r.nextFloat() * 32 - 16), dv = (float) Math.sin(wind) * 180 * k + (r.nextFloat() * 32 - 16);
                float upTop = read(summit, u - du / TEXEL, v - dv / TEXEL) * 1024;
                if (upTop >= 300) lowest = Math.min(lowest, upTop - 170);
            }
            return lowest;
        }

        float lowestMist(float u, float v) {
            return read(mist, u, v) > 0 ? read(valleyFloor, u, v) * 1024 - 4 : Float.MAX_VALUE;
        }

        // a bilinear read from the bytes at a point in texel units, clamped at the edges as the textures are
        private static float read(float[] channel, float u, float v) {
            float x = u - 0.5f, y = v - 0.5f;
            int i = (int) Math.floor(x), j = (int) Math.floor(y);
            float fx = x - i, fy = y - j;
            float a = at(channel, i, j), b = at(channel, i + 1, j), c = at(channel, i, j + 1), d = at(channel, i + 1, j + 1);
            return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy;
        }

        private static float at(float[] channel, int i, int j) {
            i = Math.max(0, Math.min(SIZE - 1, i));
            j = Math.max(0, Math.min(SIZE - 1, j));
            return CloudFloor.toByte(channel[j * SIZE + i]) / 255f;
        }

        private static float smoothstep(float lo, float hi, float x) {
            float t = Math.max(0, Math.min(1, (x - lo) / (hi - lo)));
            return t * t * (3 - 2 * t);
        }
    }
}

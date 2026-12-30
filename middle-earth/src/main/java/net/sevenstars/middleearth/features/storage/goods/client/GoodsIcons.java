package net.sevenstars.middleearth.features.storage.goods.client;

import java.util.Arrays;

/**
 * The pixel work behind the goods boxes' sprites, on plain ARGB arrays so it is unit tested without a game. A sprite is
 * 16 wide and 32 tall: the top half is the item's icon as it lies in a pile, the bottom half its average colour, which
 * the bed under the icons is drawn in. The heights stay a multiple of 16 so the block atlas keeps its mipmaps.
 */
public final class GoodsIcons {
    public static final int SIZE = 16, HEIGHT = 2 * SIZE;
    // the outline is the neighbouring edge colour at this brightness
    static final float OUTLINE = 0.45F;
    // icons darker than this (0 to 255) are lifted so they read against a bed of the same goods
    static final float DARK = 50F, LIFT_SCALE = 1.25F;
    static final int LIFT_ADD = 18;
    // a lump's rim, body and lit top, against its texture's average colour
    static final float LUMP_RIM = 0.62F, LUMP_BODY = 1.0F, LUMP_TOP = 1.14F;
    public static final int NEUTRAL = 0xFF8A8A8A;
    // two lumps, as inclusive pixel boxes: x0, y0, x1, y1
    private static final int[][] LUMPS = {{1, 5, 10, 13}, {6, 2, 15, 10}};
    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private GoodsIcons() {
    }

    /** The sprite for a flat icon of SIZE x SIZE pixels: lifted if dark, outlined, its edge bled, over its average. */
    public static int[] fromIcon(int[] icon) {
        int average = average(icon);
        int[] top = icon.clone();
        if (brightness(average) < DARK) lift(top);
        outline(top);
        bleed(top);
        return withBed(top, average);
    }

    /** The fallback for an item with no flat icon: two plain lumps at the given colour's own value. */
    public static int[] lumps(int colour) {
        int[] top = new int[SIZE * SIZE];
        for (int[] lump : LUMPS) {
            ellipse(top, lump[0], lump[1], lump[2], lump[3], shade(colour, LUMP_RIM));
            ellipse(top, lump[0] + 1, lump[1] + 1, lump[2] - 1, lump[3] - 1, shade(colour, LUMP_BODY));
            ellipse(top, lump[0] + 2, lump[1] + 1, lump[2] - 3, lump[3] - 3, shade(colour, LUMP_TOP));
        }
        bleed(top);
        return withBed(top, colour | 0xFF000000);
    }

    /** The average colour of the opaque pixels, opaque; neutral grey when there are none. */
    public static int average(int[] pixels) {
        long r = 0, g = 0, b = 0;
        int n = 0;
        for (int p : pixels) {
            if (alpha(p) == 0) continue;
            r += (p >> 16) & 0xFF;
            g += (p >> 8) & 0xFF;
            b += p & 0xFF;
            n++;
        }
        return n == 0 ? NEUTRAL : 0xFF000000 | (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
    }

    static float brightness(int colour) {
        return 0.3F * ((colour >> 16) & 0xFF) + 0.59F * ((colour >> 8) & 0xFF) + 0.11F * (colour & 0xFF);
    }

    static int shade(int colour, float factor) {
        int r = clamp(((colour >> 16) & 0xFF) * factor), g = clamp(((colour >> 8) & 0xFF) * factor), b = clamp((colour & 0xFF) * factor);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    private static void lift(int[] pixels) {
        for (int i = 0; i < pixels.length; i++) {
            int p = pixels[i];
            if (alpha(p) == 0) continue;
            int r = clamp(((p >> 16) & 0xFF) * LIFT_SCALE + LIFT_ADD), g = clamp(((p >> 8) & 0xFF) * LIFT_SCALE + LIFT_ADD);
            int b = clamp((p & 0xFF) * LIFT_SCALE + LIFT_ADD);
            pixels[i] = (p & 0xFF000000) | r << 16 | g << 8 | b;
        }
    }

    // a clear pixel touching the silhouette becomes an opaque one in the touching pixels' colour, darkened
    private static void outline(int[] pixels) {
        int[] source = pixels.clone();
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                if (alpha(source[y * SIZE + x]) != 0) continue;
                int touching = touchingColour(source, x, y);
                if (touching != 0) pixels[y * SIZE + x] = shade(touching, OUTLINE);
            }
        }
    }

    // a clear pixel next to the silhouette takes its neighbours' colour but stays clear, so filtering shows no dark rim
    private static void bleed(int[] pixels) {
        int[] source = pixels.clone();
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                if (alpha(source[y * SIZE + x]) != 0) continue;
                int touching = touchingColour(source, x, y);
                if (touching != 0) pixels[y * SIZE + x] = touching & 0x00FFFFFF;
            }
        }
    }

    // the mean colour of the opaque side neighbours, opaque; 0 when none is opaque
    private static int touchingColour(int[] pixels, int x, int y) {
        int r = 0, g = 0, b = 0, n = 0;
        for (int[] side : SIDES) {
            int nx = x + side[0], ny = y + side[1];
            if (nx < 0 || ny < 0 || nx >= SIZE || ny >= SIZE) continue;
            int p = pixels[ny * SIZE + nx];
            if (alpha(p) == 0) continue;
            r += (p >> 16) & 0xFF;
            g += (p >> 8) & 0xFF;
            b += p & 0xFF;
            n++;
        }
        return n == 0 ? 0 : 0xFF000000 | (r / n) << 16 | (g / n) << 8 | (b / n);
    }

    private static void ellipse(int[] pixels, int x0, int y0, int x1, int y1, int colour) {
        float cx = (x0 + x1 + 1) / 2F, cy = (y0 + y1 + 1) / 2F, rx = (x1 - x0 + 1) / 2F, ry = (y1 - y0 + 1) / 2F;
        for (int y = Math.max(0, y0); y <= Math.min(SIZE - 1, y1); y++) {
            for (int x = Math.max(0, x0); x <= Math.min(SIZE - 1, x1); x++) {
                float dx = (x + 0.5F - cx) / rx, dy = (y + 0.5F - cy) / ry;
                if (dx * dx + dy * dy <= 1F) pixels[y * SIZE + x] = colour;
            }
        }
    }

    private static int[] withBed(int[] top, int bed) {
        int[] sprite = new int[SIZE * HEIGHT];
        System.arraycopy(top, 0, sprite, 0, top.length);
        Arrays.fill(sprite, top.length, sprite.length, bed);
        return sprite;
    }

    private static int alpha(int p) {
        return p >>> 24;
    }

    private static int clamp(float v) {
        return Math.max(0, Math.min(255, Math.round(v)));
    }
}

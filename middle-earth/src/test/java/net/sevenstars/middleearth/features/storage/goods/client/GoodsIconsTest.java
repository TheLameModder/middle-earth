package net.sevenstars.middleearth.features.storage.goods.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The goods sprites' pixel work: an icon is outlined in a darkened copy of its own edge colour, its clear pixels take
 * the edge colour but stay clear, a dark icon is lifted, the lower half is the icon's average colour, and the lumps
 * fallback keeps its texture's own value, dark or light.
 */
class GoodsIconsTest {
    private static final int RED = 0xFFC83020, COAL = 0xFF202020, SAND = 0xFFDBCFA3;

    // a 4 x 4 square of one colour in the middle of a clear icon
    private static int[] square(int colour) {
        int[] icon = new int[GoodsIcons.SIZE * GoodsIcons.SIZE];
        for (int y = 6; y < 10; y++) {
            for (int x = 6; x < 10; x++) icon[y * GoodsIcons.SIZE + x] = colour;
        }
        return icon;
    }

    private static int at(int[] sprite, int x, int y) {
        return sprite[y * GoodsIcons.SIZE + x];
    }

    @Test
    void theOutlineIsTheEdgeColourDarkenedNotBlack() {
        int[] sprite = GoodsIcons.fromIcon(square(RED));
        assertEquals(GoodsIcons.shade(RED, GoodsIcons.OUTLINE), at(sprite, 5, 7));
        assertEquals(RED, at(sprite, 7, 7));
    }

    @Test
    void clearPixelsBeyondTheOutlineTakeItsColourButStayClear() {
        int[] sprite = GoodsIcons.fromIcon(square(RED));
        int bled = at(sprite, 4, 7);
        assertEquals(0, bled >>> 24);
        assertEquals(GoodsIcons.shade(RED, GoodsIcons.OUTLINE) & 0xFFFFFF, bled & 0xFFFFFF);
        assertEquals(0, at(sprite, 0, 0));
    }

    @Test
    void aDarkIconIsLiftedAndItsBedIsItsAverage() {
        int[] sprite = GoodsIcons.fromIcon(square(COAL));
        assertTrue(GoodsIcons.brightness(at(sprite, 7, 7)) > GoodsIcons.brightness(COAL));
        assertEquals(COAL, at(sprite, 3, GoodsIcons.SIZE + 5));
        assertEquals(GoodsIcons.SIZE * GoodsIcons.HEIGHT, sprite.length);
    }

    @Test
    void lumpsKeepTheirTexturesOwnValue() {
        int[] dark = GoodsIcons.lumps(COAL), light = GoodsIcons.lumps(SAND);
        // (5, 11) is in the first lump's body, below its highlight
        assertEquals(COAL, at(dark, 5, 11));
        assertEquals(SAND, at(light, 5, 11));
        assertEquals(SAND, at(light, 0, GoodsIcons.SIZE));
    }

    @Test
    void anIconWithNoOpaquePixelsAveragesToNeutralGrey() {
        assertEquals(GoodsIcons.NEUTRAL, GoodsIcons.average(new int[GoodsIcons.SIZE * GoodsIcons.SIZE]));
    }
}

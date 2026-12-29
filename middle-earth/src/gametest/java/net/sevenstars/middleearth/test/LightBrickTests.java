package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.test.TestContext;
import net.sevenstars.middleearth.client.light.LightBricks;

/** Light brick layout: texel order must match a GL 3D texture, or terrain reads its light from the wrong block. */
public class LightBrickTests {
    private static final int S = LightBricks.SIDE;

    @GameTest
    public void indexMatchesTextureOrder(TestContext context) {
        int[][] points = {{0, 0, 0}, {S - 1, 0, 0}, {0, S - 1, 0}, {0, 0, S - 1}, {S - 1, S - 1, S - 1}, {1, 2, 3}, {1, 3, 2}};
        for (int[] p : points) {
            int expected = p[0] + S * (p[1] + S * p[2]);
            context.assertEquals(expected, LightBricks.index(p[0], p[1], p[2]), "texel " + p[0] + " " + p[1] + " " + p[2]);
        }
        context.assertTrue(LightBricks.index(1, 2, 3) != LightBricks.index(1, 3, 2), "y and z are distinct axes");
        context.complete();
    }

    @GameTest
    public void dilateFillsAxisNeighbours(TestContext context) {
        short[] brick = new short[LightBricks.TEXELS];
        short open = LightBricks.pack(9, 4, 2, 15);
        brick[LightBricks.index(5, 9, 2)] = open;
        short[] out = LightBricks.dilate(brick);
        int[][] neighbours = {{4, 9, 2}, {6, 9, 2}, {5, 8, 2}, {5, 10, 2}, {5, 9, 1}, {5, 9, 3}};
        for (int[] n : neighbours)
            context.assertEquals(open, out[LightBricks.index(n[0], n[1], n[2])], "neighbour " + n[0] + " " + n[1] + " " + n[2]);
        context.assertEquals((short) 0, out[LightBricks.index(5, 2, 9)], "the y/z-swapped point stays solid");
        context.assertEquals(open, out[LightBricks.index(5, 9, 2)], "the open texel keeps its light");
        context.complete();
    }
}

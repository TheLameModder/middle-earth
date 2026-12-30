package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.test.TestContext;
import net.sevenstars.middleearth.features.generation.caves.Labyrinths;
import net.sevenstars.middleearth.features.generation.caves.MistyPeaks;
import net.sevenstars.middleearth.features.generation.map.MiddleEarthMapConfigs;

/**
 * The peaks the deep caves, mithril and orc mazes answer to sit on the running map's mountains: points on each summit
 * count as under it, and the old half-size points, out on the lowland to the north-west, do not. The orc mazes thicken
 * at Gundabad's summit and camps under Caradhras are dwarf camps.
 */
public class MistyPeakTests {
    // summits on the iteration-4 map, read from its base heights and biomes
    private static final int[][] MORIA_SUMMITS = {{96928, 71940}, {96752, 73314}, {98394, 72508}};
    private static final int[] GUNDABAD_SUMMIT = {101100, 40020};
    // the same peaks at the half-size positions the tables once held
    private static final int[][] OLD_POINTS = {{48464, 35970}, {48376, 36657}, {49197, 36254}, {50550, 20010}};

    @GameTest
    public void peaksSitOnTheRunningMap(TestContext ctx) {
        if (MiddleEarthMapConfigs.MAP_ITERATION != 4) {
            ctx.complete();
            return;
        }
        for (int[] p : MORIA_SUMMITS) {
            ctx.assertTrue(MistyPeaks.underMoria(p[0], p[1]), p[0] + " " + p[1] + " is not under Moria's mountains");
            ctx.assertTrue(MistyPeaks.nearAny(p[0], p[1]), p[0] + " " + p[1] + " is not near the peaks");
        }
        ctx.assertTrue(MistyPeaks.nearAny(GUNDABAD_SUMMIT[0], GUNDABAD_SUMMIT[1]), "Gundabad's summit is not near the peaks");
        ctx.assertTrue(!MistyPeaks.underMoria(GUNDABAD_SUMMIT[0], GUNDABAD_SUMMIT[1]), "Gundabad's summit counts as Moria");
        for (int[] p : OLD_POINTS)
            ctx.assertTrue(!MistyPeaks.nearAny(p[0], p[1]), "the old half-size point " + p[0] + " " + p[1] + " still counts as near the peaks");
        ctx.complete();
    }

    @GameTest
    public void labyrinthsAnswerToTheRunningMap(TestContext ctx) {
        if (MiddleEarthMapConfigs.MAP_ITERATION != 4) {
            ctx.complete();
            return;
        }
        int[] old = OLD_POINTS[3];
        ctx.assertTrue(Labyrinths.mazeShare(GUNDABAD_SUMMIT[0], GUNDABAD_SUMMIT[1]) > 0.85, "the mazes don't thicken at Gundabad");
        ctx.assertTrue(Labyrinths.mazeShare(old[0], old[1]) == 0.3, "the old Gundabad point still thickens the mazes: " + Labyrinths.mazeShare(old[0], old[1]));
        ctx.assertTrue(Labyrinths.dwarfShare(MORIA_SUMMITS[0][0], MORIA_SUMMITS[0][1]) > 0.95, "a camp under Caradhras is not a dwarf camp");
        ctx.assertTrue(Labyrinths.dwarfShare(GUNDABAD_SUMMIT[0], GUNDABAD_SUMMIT[1]) < 0.05, "a camp at Gundabad is a dwarf camp");
        ctx.complete();
    }
}

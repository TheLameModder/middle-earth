package net.sevenstars.middleearth.features.generation.caves;

import net.sevenstars.middleearth.features.generation.placement.SitedSpread;

/**
 * The Misty Mountains' great peaks that the deep caves, veins and orc mazes answer to: Gundabad, Moria's three mountains
 * (Caradhras, Celebdil, Fanuidhol) and the heart of Moria between them. The points are authored on the iteration-3 map
 * and scaled once to the running one.
 */
public final class MistyPeaks {
    /** how far from a peak, in blocks, still counts as under it */
    public static final int REACH = 2500;

    public static final int GUNDABAD_X = SitedSpread.scaled(50550), GUNDABAD_Z = SitedSpread.scaled(20010);
    /** the heart of Moria, between its three mountains */
    public static final int MORIA_X = SitedSpread.scaled(48600), MORIA_Z = SitedSpread.scaled(36300);

    private static final int[][] MORIA = scaled(new int[][]{{48464, 35970}, {48376, 36657}, {49197, 36254}});
    private static final int[][] ALL = join(new int[][]{{GUNDABAD_X, GUNDABAD_Z}}, MORIA);

    private MistyPeaks() {
    }

    /** whether a column lies within REACH of one of Moria's three mountains */
    public static boolean underMoria(int x, int z) {
        return near(MORIA, x, z);
    }

    /** whether a column lies within REACH of Gundabad or one of Moria's three mountains */
    public static boolean nearAny(int x, int z) {
        return near(ALL, x, z);
    }

    private static boolean near(int[][] peaks, int x, int z) {
        for (int[] peak : peaks) {
            long dx = x - peak[0], dz = z - peak[1];
            if (dx * dx + dz * dz < (long) REACH * REACH) return true;
        }
        return false;
    }

    private static int[][] scaled(int[][] authored) {
        int[][] out = new int[authored.length][];
        for (int i = 0; i < authored.length; i++) out[i] = new int[]{SitedSpread.scaled(authored[i][0]), SitedSpread.scaled(authored[i][1])};
        return out;
    }

    private static int[][] join(int[][] a, int[][] b) {
        int[][] out = new int[a.length + b.length][];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }
}

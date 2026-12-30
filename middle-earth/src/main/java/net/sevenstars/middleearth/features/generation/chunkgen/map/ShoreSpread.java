package net.sevenstars.middleearth.features.generation.chunkgen.map;

/**
 * The one rule for how water spreads at a shore. A column's water level comes from its own rules (lake, graded river,
 * bank cut-offs), but its ground is blended between lattice corners that sit at each map pixel's west/north edge while
 * the water mask covers the whole pixel, so on one side a bank's ground dips under the water up to LATTICE-1 blocks
 * before the mask says water: dry ledges walled by water. Water spreads from a column whose ground really is under it
 * into side neighbours whose ground is too, up to PASSES columns; filling still stops at each column's ground, so banks
 * above the water are untouched. The chunk generator fills water by it, and the lake shelf reads it to know which
 * columns hold water.
 */
public final class ShoreSpread {
    public static final int PASSES = 3;

    private ShoreSpread() {
    }

    /**
     * The water levels after spreading, over a grid stored row by row (width columns to a row): level holds each column's
     * own water where its ground is under it, Integer.MIN_VALUE elsewhere, and ground each column's ground top. The
     * outer passes columns of each side can't be reached from beyond the grid, so a caller pads by passes and reads
     * only the inside. Neither array is changed.
     */
    public static int[] spread(int[] level, float[] ground, int width, int height, int passes) {
        int[] out = level;
        for (int pass = 1; pass <= passes; pass++) {
            int[] next = out.clone();
            for (int r = pass; r < height - pass; r++)
                for (int c = pass; c < width - pass; c++) {
                    int at = r * width + c;
                    int n = Math.max(Math.max(out[at + width], out[at - width]), Math.max(out[at + 1], out[at - 1]));
                    if (n > out[at] && ground[at] < n) next[at] = n;
                }
            out = next;
        }
        return out;
    }
}

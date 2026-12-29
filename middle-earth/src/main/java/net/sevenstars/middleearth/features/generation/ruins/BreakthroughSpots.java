package net.sevenstars.middleearth.features.generation.ruins;

/**
 * Where a Himring breakthrough rots through: the spot search of HimringBreakthroughPiece, over cells read through
 * {@link Cells}, so it runs without a world. The spot is the first column (by x, then z) whose floor is a full block
 * with two blocks of air over it; with at least MIN_DEPTH of still water under it and only rock or air between; whose
 * 3 x 3 round it has the same floor and water; and whose ring of cells round that 3 x 3 holds no fluid between the
 * floor and the water.
 */
public final class BreakthroughSpots {
    public static final int MIN_DEPTH = 3;
    private static final int NONE = Integer.MIN_VALUE;

    /** what the search needs to know of a block */
    public enum Cell {
        AIR,
        /** a full block with no block entity and no fluid */
        ROCK,
        /** a full block with a block entity: it can be a floor, never part of the shaft */
        FULL_OTHER,
        /** still water, waterlogged blocks included */
        STILL_WATER,
        /** any other fluid, flowing water included */
        OTHER_FLUID,
        /** anything else: slabs, stairs, plants and the like */
        OTHER;

        boolean full() {
            return this == ROCK || this == FULL_OTHER;
        }

        boolean fluid() {
            return this == STILL_WATER || this == OTHER_FLUID;
        }
    }

    @FunctionalInterface
    public interface Cells {
        Cell at(int x, int y, int z);
    }

    /** the search's heights: water is looked for down to minY, floors from maxY - 2 down to split */
    public record Heights(int minY, int split, int maxY) {}

    public record Spot(int x, int z, int floor, int water) {}

    private BreakthroughSpots() {}

    /** the spot in x0..x1, z0..z1, or null when none passes */
    public static Spot find(Cells cells, Heights heights, int x0, int x1, int z0, int z1) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                int floor = floorAt(cells, heights, x, z);
                if (floor == NONE) continue;
                int water = waterUnder(cells, heights, x, z, floor);
                if (water == NONE) continue;
                if (square(cells, heights, x, z, floor, water) && sealed(cells, x, z, floor, water)) return new Spot(x, z, floor, water);
            }
        }
        return null;
    }

    // the highest walkable floor: a full block with two blocks of air over it
    private static int floorAt(Cells cells, Heights heights, int x, int z) {
        for (int y = heights.maxY() - 2; y >= heights.split(); y--) {
            if (cells.at(x, y, z).full() && cells.at(x, y + 1, z) == Cell.AIR && cells.at(x, y + 2, z) == Cell.AIR) return y;
        }
        return NONE;
    }

    // the top of the water under the floor, when only rock or air lies between and it is deep enough
    private static int waterUnder(Cells cells, Heights heights, int x, int z, int floor) {
        for (int y = floor - 1; y >= heights.minY(); y--) {
            Cell cell = cells.at(x, y, z);
            if (cell == Cell.STILL_WATER) return deep(cells, heights, x, y, z) ? y : NONE;
            if (cell != Cell.AIR && cell != Cell.ROCK) return NONE;
        }
        return NONE;
    }

    private static boolean deep(Cells cells, Heights heights, int x, int top, int z) {
        for (int d = 1; d < MIN_DEPTH; d++) {
            if (top - d < heights.minY() || cells.at(x, top - d, z) != Cell.STILL_WATER) return false;
        }
        return true;
    }

    private static boolean square(Cells cells, Heights heights, int x, int z, int floor, int water) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (floorAt(cells, heights, x + dx, z + dz) != floor || waterUnder(cells, heights, x + dx, z + dz, floor) != water) return false;
            }
        }
        return true;
    }

    // nothing liquid in the ring round the shaft, between the floor and the water
    private static boolean sealed(Cells cells, int x, int z, int floor, int water) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (Math.abs(dx) < 2 && Math.abs(dz) < 2) continue;
                for (int y = water + 1; y < floor; y++) {
                    if (cells.at(x + dx, y, z + dz).fluid()) return false;
                }
            }
        }
        return true;
    }
}

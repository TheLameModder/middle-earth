package net.sevenstars.middleearth.features.generation.ruins;

import net.sevenstars.middleearth.features.generation.ruins.BreakthroughSpots.Cell;
import net.sevenstars.middleearth.features.generation.ruins.BreakthroughSpots.Heights;
import net.sevenstars.middleearth.features.generation.ruins.BreakthroughSpots.Spot;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The rotten-floor spot search, on made-up columns: still water at rows 1-3, rock 4-6, the Catacombs floor at row 7 with
 * air over it, rock again from row 10. The search runs over x and z 2..8 and takes the first spot that passes.
 */
class BreakthroughSpotsTest {
    private static final Heights HEIGHTS = new Heights(0, 7, 11);
    private static final int FROM = 2, TO = 8;
    private static final int FLOOR = 7, WATER_TOP = 3;

    /** the layered columns, with single cells changed */
    private static final class Columns {
        private final Map<Long, Cell> changed = new HashMap<>();
        private Cell water = Cell.STILL_WATER, floor = Cell.ROCK, shaft = Cell.ROCK;
        private int waterBottom = 1;

        Columns set(int x, int y, int z, Cell cell) {
            changed.put(key(x, y, z), cell);
            return this;
        }

        Cell at(int x, int y, int z) {
            Cell cell = changed.get(key(x, y, z));
            if (cell != null) return cell;
            if (y >= waterBottom && y <= WATER_TOP) return water;
            if (y > WATER_TOP && y < FLOOR) return shaft;
            if (y == FLOOR) return floor;
            if (y == FLOOR + 1 || y == FLOOR + 2) return Cell.AIR;
            return Cell.ROCK;
        }

        Spot find() {
            return BreakthroughSpots.find(this::at, HEIGHTS, FROM, TO, FROM, TO);
        }

        private static long key(int x, int y, int z) {
            return ((long) x << 40) ^ ((long) y << 20) ^ z;
        }
    }

    @Test
    void flatFloorOverDeepWaterTakesTheFirstColumn() {
        assertEquals(new Spot(FROM, FROM, FLOOR, WATER_TOP), new Columns().find());
    }

    @Test
    void shallowWaterIsNoSpot() {
        Columns columns = new Columns();
        columns.waterBottom = WATER_TOP - BreakthroughSpots.MIN_DEPTH + 2;
        assertNull(columns.find());
    }

    @Test
    void flowingWaterIsNoSpot() {
        Columns columns = new Columns();
        columns.water = Cell.OTHER_FLUID;
        assertNull(columns.find());
    }

    @Test
    void aFloorWithABlockEntityStillCounts() {
        Columns columns = new Columns();
        columns.floor = Cell.FULL_OTHER;
        assertEquals(new Spot(FROM, FROM, FLOOR, WATER_TOP), columns.find());
    }

    @Test
    void theShaftMayHoldOnlyRockOrAir() {
        Columns chest = new Columns();
        chest.shaft = Cell.FULL_OTHER;
        assertNull(chest.find());
        Columns slab = new Columns();
        slab.shaft = Cell.OTHER;
        assertNull(slab.find());
        Columns cave = new Columns();
        cave.shaft = Cell.AIR;
        assertEquals(new Spot(FROM, FROM, FLOOR, WATER_TOP), cave.find());
    }

    @Test
    void aBlockedColumnMovesTheSpotPastItsSquare() {
        // a slab in the shaft at x 3 rules out every spot whose 3 x 3 reaches x 3
        Columns columns = new Columns();
        for (int z = 0; z <= TO + 2; z++) columns.set(3, 5, z, Cell.OTHER);
        assertEquals(new Spot(5, FROM, FLOOR, WATER_TOP), columns.find());
    }

    @Test
    void aHoleInTheFloorBreaksTheSquare() {
        Columns columns = new Columns().set(3, FLOOR, 3, Cell.AIR);
        assertEquals(new Spot(FROM, 5, FLOOR, WATER_TOP), columns.find());
    }

    @Test
    void fluidInTheRingStopsTheShaft() {
        // water two out from the shaft could pour in, so the spot moves until the ring misses it
        Columns columns = new Columns().set(4, 5, FROM, Cell.OTHER_FLUID);
        assertEquals(new Spot(FROM, 5, FLOOR, WATER_TOP), columns.find());
    }

    @Test
    void aWetFloorIsNoFloor() {
        Columns columns = new Columns();
        for (int x = 0; x <= TO + 2; x++) {
            for (int z = 0; z <= TO + 2; z++) columns.set(x, FLOOR + 1, z, Cell.STILL_WATER);
        }
        assertNull(columns.find());
    }
}

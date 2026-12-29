package net.sevenstars.middleearth.features.ruinworks;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Shard arithmetic for every approved vessel size (8, 10, 12): mends add up, the last shard makes the vessel whole,
 * a grid that would pass the whole count never matches, loose shards start a pot from 2 to whole - 1, and the stages
 * fall where the approved table puts them.
 */
class MendingTest {
    private static final int[] SIZES = {8, 10, 12};

    @Test
    void mendsAddUpAndNeverPassWhole() {
        for (int whole : SIZES) {
            for (int held = 1; held < whole; held++) {
                for (int added = 1; added <= 8; added++) {
                    int total = held + added;
                    int expected = total <= whole ? total : Mending.NONE;
                    assertEquals(expected, Mending.craft(held, added, whole), held + " + " + added + " of " + whole);
                }
            }
        }
    }

    @Test
    void looseShardsStartAPotBelowTheFullSet() {
        for (int whole : SIZES) {
            assertEquals(Mending.NONE, Mending.craft(0, 1, whole), "one shard alone is not a pot");
            for (int added = 2; added < whole && added <= 9; added++) assertEquals(added, Mending.craft(0, added, whole));
            if (whole <= 9) assertEquals(Mending.NONE, Mending.craft(0, whole, whole), "a full set alone is the ring recipe's");
        }
    }

    @Test
    void oneShardInPlace() {
        assertEquals(5, Mending.addOne(4, 8));
        assertEquals(8, Mending.addOne(7, 8));
    }

    @Test
    void stagesMatchTheTable() {
        int[][] lastOfStage = {{8, 2, 5}, {10, 3, 6}, {12, 4, 8}};
        for (int[] row : lastOfStage) {
            int whole = row[0];
            for (int held = 1; held < whole; held++) {
                int expected = held <= row[1] ? 1 : held <= row[2] ? 2 : 3;
                assertEquals(expected, Mending.stage(held, whole), held + " of " + whole);
            }
        }
    }
}

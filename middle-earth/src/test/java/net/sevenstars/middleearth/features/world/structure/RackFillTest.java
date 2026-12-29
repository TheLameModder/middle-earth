package net.sevenstars.middleearth.features.world.structure;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RackFillTest {
    private static final int SLOTS = 3, SEEDS = 1000;

    private static int count(boolean[] filled) {
        int n = 0;
        for (boolean slot : filled) if (slot) n++;
        return n;
    }

    @Test
    void theSameSeedChoosesTheSameSlots() {
        for (long seed = 0; seed < SEEDS; seed++)
            assertArrayEquals(RackFill.choose(SLOTS, 0.6F, 1, new SplittableRandom(seed)), RackFill.choose(SLOTS, 0.6F, 1, new SplittableRandom(seed)));
    }

    @Test
    void neverFewerThanMinAndNotAlwaysFull() {
        boolean partial = false;
        for (long seed = 0; seed < SEEDS; seed++) {
            boolean[] filled = RackFill.choose(SLOTS, 0.6F, 1, new SplittableRandom(seed));
            assertTrue(count(filled) >= 1, "seed " + seed + " filled " + Arrays.toString(filled));
            partial |= count(filled) < SLOTS;
        }
        assertTrue(partial, "every rack was full");
    }

    @Test
    void aMinAboveTheSlotsFillsEverySlotAndNoMore() {
        for (long seed = 0; seed < SEEDS; seed++) assertTrue(count(RackFill.choose(2, 0F, 5, new SplittableRandom(seed))) == 2);
    }

    @Test
    void aZeroChanceFillsExactlyMin() {
        for (long seed = 0; seed < SEEDS; seed++) assertTrue(count(RackFill.choose(SLOTS, 0F, 2, new SplittableRandom(seed))) == 2);
    }
}

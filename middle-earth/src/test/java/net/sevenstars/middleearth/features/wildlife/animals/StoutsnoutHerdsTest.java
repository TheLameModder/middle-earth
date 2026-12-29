package net.sevenstars.middleearth.features.wildlife.animals;

import net.minecraft.util.math.random.Random;
import org.junit.jupiter.api.Test;

import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// How often a Great Stoutsnout turns up, and how a chunk's truffle finds run out and come back.
class StoutsnoutHerdsTest {
    private static final int ROLLS = 10_000;

    private static int count(Predicate<Random> roll, long seed) {
        Random random = Random.create(seed);
        int hits = 0;
        for (int i = 0; i < ROLLS; i++) if (roll.test(random)) hits++;
        return hits;
    }

    // within four standard deviations of the expected count
    private static void assertNear(float chance, int hits, String what) {
        double expected = chance * ROLLS, spread = 4 * Math.sqrt(ROLLS * chance * (1 - chance));
        assertTrue(Math.abs(hits - expected) <= spread, what + ": " + hits + " of " + ROLLS + ", expected about " + expected);
    }

    @Test
    void bredGreatOddsFollowTheParents() {
        assertEquals(0.03F, StoutsnoutHerds.bredGreatChance(0));
        assertEquals(0.25F, StoutsnoutHerds.bredGreatChance(1));
        assertEquals(0.60F, StoutsnoutHerds.bredGreatChance(2));
        for (int parents = 0; parents <= 2; parents++) {
            int greatParents = parents;
            assertNear(StoutsnoutHerds.bredGreatChance(parents), count(random -> StoutsnoutHerds.bredGreat(greatParents, random), 17 + parents),
                    parents + " Great parents");
        }
    }

    @Test
    void aWildHerdIsGreatAboutOneTimeInTwelve() {
        assertNear(StoutsnoutHerds.WILD_GREAT_CHANCE, count(StoutsnoutHerds::wildGreat, 29), "wild herds");
    }

    @Test
    void aChunkRunsOutAfterFourFinds() {
        TruffleGround.Digs digs = TruffleGround.Digs.NONE;
        for (int find = 0; find < TruffleGround.FINDS_PER_CHUNK; find++) {
            assertFalse(digs.depleted(10), "depleted after " + find + " finds");
            digs = digs.found(10);
        }
        assertTrue(digs.depleted(10), "four finds did not deplete the chunk");
        assertTrue(digs.depleted(10 + TruffleGround.RESET_DAYS - 1), "the chunk came back too soon");
    }

    @Test
    void aChunkComesBackAfterThreeDays() {
        TruffleGround.Digs digs = new TruffleGround.Digs(TruffleGround.FINDS_PER_CHUNK, 10);
        long later = 10 + TruffleGround.RESET_DAYS;
        assertFalse(digs.depleted(later), "still depleted after three days");
        assertEquals(1, digs.found(later).finds(), "the count did not start again");
    }
}

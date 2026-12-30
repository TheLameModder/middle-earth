package net.sevenstars.middleearth.features.world.settlement;

import com.mojang.serialization.JsonOps;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HerdBookTest {
    private static final BlockPos GROUND = new BlockPos(10, 64, -20);
    private static final Identifier DEER = Identifier.of("middle-earth", "deer");
    private static final double EPSILON = 1e-9;
    private static final double NEAR_PEAK = 0.15;
    private static final int NEAR_PEAK_ANIMALS = 2;
    private static final DoubleSupplier ALWAYS = () -> 0.0;
    private static final DoubleSupplier NEVER = () -> 1.0;
    private static final Identifier COW = Identifier.ofVanilla("cow");
    private static final Identifier SHEEP = Identifier.ofVanilla("sheep");
    private static final int ROOMY = 10;
    private static final int PLAINS = 9;
    private static final int WANDER_DAYS = 200;

    @Test
    void withoutAPairNothingGrows() {
        HerdBook.Herd herd = new HerdBook.Herd(1, 6, 0, 0, 0);
        assertEquals(1, herd.advance(30).adults(), EPSILON, "a lone animal raises no young");
    }

    @Test
    void pairsRaiseYoungUpToThePeak() {
        HerdBook.Herd herd = new HerdBook.Herd(4, 10, 0, 0, 0);
        assertEquals(4.5, herd.advance(1).adults(), EPSILON, "two pairs, a quarter young each");
        assertEquals(10, herd.advance(200).adults(), EPSILON, "never past the most the ground has held");
    }

    @Test
    void allowanceFollowsTheAdultsAboveTheFloor() {
        // One day's take from a herd held at its peak, by adults
        double[][] rows = {{2, 0}, {3, 0.1}, {4, 0.2}, {10, 0.8}, {20, 1.8}};
        for(double[] row : rows) {
            HerdBook.Herd herd = new HerdBook.Herd(row[0], (int) row[0], 0, 0, 0);
            assertEquals(row[1], herd.advance(1).allowance(), EPSILON, row[0] + " adults");
        }
        assertEquals(HerdBook.MAX_ALLOWANCE, new HerdBook.Herd(20, 20, 0, 0, 0).advance(50).allowance(), EPSILON, "banked kills are capped");
    }

    @Test
    void theLastPairIsNeverTaken() {
        HerdBook.Herd pair = new HerdBook.Herd(2, 2, 0, HerdBook.MAX_ALLOWANCE, 0);
        assertFalse(pair.canTake(), "a pair is the floor");
        HerdBook.Herd three = new HerdBook.Herd(3, 3, 0, 1, 0);
        assertTrue(three.canTake(), "one above the pair, with a kill spare");
        assertFalse(three.took().canTake(), "and then no more");
    }

    @Test
    void takingTheAllowanceKeepsEveryHerdNearItsPeak() {
        for(int adults = HerdBook.FLOOR; adults <= 64; adults++) {
            HerdBook.Herd herd = new HerdBook.Herd(adults, adults, 0, 0, 0);
            double lowest = adults;
            for(long day = 1; day <= 100; day++) {
                herd = herd.advance(day);
                while(herd.canTake())
                    herd = herd.took();
                lowest = Math.min(lowest, herd.adults());
            }
            // Births stop at the peak while the take goes on, so a herd settles a little under it
            assertTrue(lowest >= adults - Math.max(NEAR_PEAK_ANIMALS, NEAR_PEAK * adults), adults + " adults stay near the peak, fell to " + lowest);
            assertTrue(lowest >= HerdBook.FLOOR, adults + " adults never fall below the floor");
        }
    }

    @Test
    void aLiveCountReplacesTheEstimate() {
        HerdBook.Herd herd = new HerdBook.Herd(8, 8, 0, 0.5, 0).counted(5, 2);
        assertEquals(5, herd.adults(), EPSILON, "the count wins");
        assertEquals(8, herd.peak(), "the peak stays");
        assertEquals(12, herd.counted(12, 3).peak(), "a bigger count raises it");
    }

    @Test
    void birthsAreOncePerDay() {
        HerdBook.Herd herd = HerdBook.Herd.firstCount(6, 4);
        assertFalse(herd.canBirth(4), "not on the day it is first seen");
        assertTrue(herd.canBirth(5), "the next day");
        assertFalse(herd.rolledBirths(5).canBirth(5), "and only once");
        assertEquals(0, HerdBook.Herd.birthChance(0), EPSILON, "no pair, no young");
        assertEquals(0.25, HerdBook.Herd.birthChance(1), EPSILON, "one pair");
    }

    @Test
    void offscreenHuntingNeedsDemandAndSpareGame() {
        HerdBook book = new HerdBook();
        assertEquals(2, book.offscreenWorkers(2, true, 0), EPSILON, "no ground counted yet: hunting as before");
        assertEquals(0, book.offscreenWorkers(2, false, 0), EPSILON, "nothing wanted, nothing hunted");

        book.put(GROUND, DEER, new HerdBook.Herd(10, 10, 0, 2, 0));
        assertEquals(1, book.offscreenWorkers(2, true, 0), EPSILON, "two spare kills keep one worker busy");
        assertEquals(0, book.get(GROUND, DEER).allowance(), EPSILON, "the kills are spent");
        assertEquals(8, book.get(GROUND, DEER).adults(), EPSILON, "and come off the herd");
    }

    @Test
    void huntingGroundsStayBounded() {
        HerdBook book = new HerdBook();
        for(int i = 0; i < HerdBook.MAX_GROUNDS + 4; i++)
            book.put(GROUND.east(i), DEER, HerdBook.Herd.firstCount(4, 0));
        int kept = 0;
        for(int i = 0; i < HerdBook.MAX_GROUNDS + 4; i++)
            kept += book.get(GROUND.east(i), DEER) == null ? 0 : 1;
        assertEquals(HerdBook.MAX_GROUNDS, kept, "past the cap a ground is left unrecorded");
    }

    @Test
    void theBookSurvivesSaveAndLoad() {
        HerdBook book = new HerdBook();
        book.put(GROUND, DEER, new HerdBook.Herd(7.25, 9, 3, 1.5, 2));
        book.put(GROUND.north(40), Identifier.ofVanilla("rabbit"), HerdBook.Herd.firstCount(5, 3));
        book.setCapacity(GROUND, 9);
        var encoded = HerdBook.CODEC.encodeStart(JsonOps.INSTANCE, book).getOrThrow();
        assertEquals(book, HerdBook.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow());
    }

    @Test
    void theCensusLeavesUncountedGroundsAlone() {
        HerdBook book = new HerdBook();
        HerdBook.Herd away = new HerdBook.Herd(6, 8, 0, 1, 0);
        book.put(GROUND, DEER, new HerdBook.Herd(6, 8, 0, 1, 0));
        book.put(GROUND.north(80), DEER, away);
        book.census(Map.of(GROUND, Map.of(DEER, new HerdBook.Tally(3, 0))), 1, NEVER);
        assertEquals(3, book.get(GROUND, DEER).adults(), EPSILON, "the counted ground takes the live count");
        assertEquals(away, book.get(GROUND.north(80), DEER), "a ground not counted in full keeps its estimate");
        book.census(Map.of(GROUND, Map.of()), 2, NEVER);
        assertEquals(0, book.get(GROUND, DEER).adults(), EPSILON, "a counted ground with none in sight has none");
    }

    @Test
    void theCensusRollsYoungOnceADayBelowThePeak() {
        HerdBook book = new HerdBook();
        book.setCapacity(GROUND, ROOMY);
        book.put(GROUND, DEER, new HerdBook.Herd(4, 6, 0, 0, 0));
        Map<BlockPos, Map<Identifier, HerdBook.Tally>> four = Map.of(GROUND, Map.of(DEER, new HerdBook.Tally(4, 0)));
        assertEquals(List.of(new HerdBook.Birth(GROUND, DEER)), book.census(four, 1, ALWAYS), "two pairs below the peak");
        assertEquals(List.of(), book.census(four, 1, ALWAYS), "one roll a day");
        assertEquals(List.of(), book.census(Map.of(GROUND, Map.of(DEER, new HerdBook.Tally(4, 2))), 2, ALWAYS), "adults and young at the peak");
        assertEquals(List.of(), book.census(Map.of(GROUND, Map.of(DEER, new HerdBook.Tally(1, 0))), 3, ALWAYS), "no pair, no young");
        assertEquals(List.of(), book.census(Map.of(GROUND.south(80), Map.of(DEER, new HerdBook.Tally(4, 0))), 3, ALWAYS),
                "no young on a ground's first count");
    }

    @Test
    void capacityFollowsTheBiomesOwnSpawns() {
        // Vanilla 1.21.11 creature spawns: weight times mean group of the hunted kinds, and every creature weight
        assertEquals(9, HerdBook.capacity(HerdBook.naturalPerChunk(0.1, 160, 46)), "plains");
        assertEquals(9, HerdBook.capacity(HerdBook.naturalPerChunk(0.1, 160, 45)), "forest");
        assertEquals(4, HerdBook.capacity(HerdBook.naturalPerChunk(0.07, 25, 11)), "snowy plains: rabbits");
        assertEquals(6, HerdBook.capacity(HerdBook.naturalPerChunk(0.1, 30, 13)), "desert: rabbits, its camels not hunted");
        assertEquals(0, HerdBook.capacity(HerdBook.naturalPerChunk(0.1, 0, 4)), "no hunted kinds, no capacity");
        assertEquals(HerdBook.MAX_CAPACITY, HerdBook.capacity(HerdBook.naturalPerChunk(0.5, 1000, 1)), "never past the ceiling");
    }

    @Test
    void everyKindSharesTheGroundsCapacity() {
        HerdBook book = new HerdBook();
        book.setCapacity(GROUND, ROOMY);
        book.put(GROUND, COW, new HerdBook.Herd(5, 6, 0, 0, 0));
        book.put(GROUND, SHEEP, new HerdBook.Herd(3, 4, 0, 0, 0));
        Map<BlockPos, Map<Identifier, HerdBook.Tally>> full = Map.of(GROUND, Map.of(
                COW, new HerdBook.Tally(5, 0), SHEEP, new HerdBook.Tally(3, 2)));
        assertEquals(List.of(), book.census(full, 1, ALWAYS), "each kind is below its own peak, but the ground is full");
        Map<BlockPos, Map<Identifier, HerdBook.Tally>> room = Map.of(GROUND, Map.of(
                COW, new HerdBook.Tally(5, 0), SHEEP, new HerdBook.Tally(3, 0)));
        assertEquals(2, book.census(room, 2, ALWAYS).size(), "with two places free both kinds have young");
    }

    @Test
    void peaksAreCutToTheirShareOfTheCapacity() {
        HerdBook book = new HerdBook();
        book.setCapacity(GROUND, ROOMY);
        book.census(Map.of(GROUND, Map.of(COW, new HerdBook.Tally(14, 0))), 1, NEVER);
        assertEquals(ROOMY, book.get(GROUND, COW).peak(), "animals wandering in can't raise the peak past the capacity");
        book.put(GROUND, SHEEP, new HerdBook.Herd(8, 8, 1, 0, 1));
        book.census(Map.of(GROUND, Map.of(COW, new HerdBook.Tally(8, 0), SHEEP, new HerdBook.Tally(8, 0))), 2, NEVER);
        int shared = book.get(GROUND, COW).peak() + book.get(GROUND, SHEEP).peak();
        assertTrue(shared <= ROOMY && shared >= ROOMY - 1, "two kinds share it, rounded down: " + shared);
    }

    @Test
    void kindsCutToTheirShareCanStillBreed() {
        HerdBook book = new HerdBook();
        book.setCapacity(GROUND, PLAINS);
        Map<Identifier, HerdBook.Tally> four = new HashMap<>();
        for(String kind : List.of("cow", "sheep", "pig", "chicken")) {
            book.put(GROUND, Identifier.ofVanilla(kind), new HerdBook.Herd(4, 4, 0, 0, 0));
            four.put(Identifier.ofVanilla(kind), new HerdBook.Tally(2, 0));
        }
        assertEquals(1, book.census(Map.of(GROUND, four), 1, ALWAYS).size(), "hunted down to pairs, one place free: one young");
        for(HerdBook.Herd herd : book.herdsOn(GROUND).values())
            assertTrue(herd.peak() > HerdBook.FLOOR, "no peak is cut to the floor");
        four.put(COW, new HerdBook.Tally(2, 1));
        assertEquals(List.of(), book.census(Map.of(GROUND, four), 2, ALWAYS), "and never past the capacity");
    }

    @Test
    void animalsWanderingBetweenGroundsNeverRaiseTheTotal() {
        BlockPos a = GROUND;
        BlockPos b = GROUND.north(80);
        HerdBook book = new HerdBook();
        book.setCapacity(a, ROOMY);
        book.setCapacity(b, ROOMY);
        book.put(a, COW, new HerdBook.Herd(4, ROOMY, 0, 0, 0));
        book.put(b, COW, new HerdBook.Herd(0, ROOMY, 0, 0, 0));
        int herd = 4;
        int most = 0;
        for(int day = 1; day <= WANDER_DAYS; day++) {
            // All but a pair crowd onto one ground, the pair onto the other, and they swap each day
            int pair = Math.min(2, herd);
            int atA = day % 2 == 0 ? herd - pair : pair;
            List<HerdBook.Birth> births = book.census(Map.of(
                    a, Map.of(COW, new HerdBook.Tally(atA, 0)),
                    b, Map.of(COW, new HerdBook.Tally(herd - atA, 0))), day, ALWAYS);
            herd += births.size();
            most = Math.max(most, herd);
            assertTrue(book.get(a, COW).peak() <= ROOMY && book.get(b, COW).peak() <= ROOMY, "no peak passes its ground's capacity");
        }
        assertEquals(2 * ROOMY, most, "the herd fills both grounds and no more, however it wanders");
    }
}

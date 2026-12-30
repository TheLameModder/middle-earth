package net.sevenstars.middleearth.features.world.settlement;

import net.minecraft.util.Identifier;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConverterInputsTest {
    private static final Identifier RAW_MEAT = Identifier.of("c", "foods/raw_meat");
    private static final Identifier VEGETABLES = Identifier.of("c", "foods/vegetable");
    private static final Identifier MUTTON = Identifier.ofVanilla("mutton");
    private static final Identifier BEEF = Identifier.ofVanilla("beef");
    private static final Identifier CARROT = Identifier.ofVanilla("carrot");
    private static final Identifier STONE = Identifier.ofVanilla("cobblestone");
    private static final Map<Identifier, Set<Identifier>> TAGS = Map.of(RAW_MEAT, Set.of(MUTTON, BEEF), VEGETABLES, Set.of(CARROT));
    private static final SettlementNeeds.Goods GOODS = (item, tag) -> TAGS.getOrDefault(tag, Set.of()).contains(item);
    private static final List<JobOutput.Use> COOK = List.of(new JobOutput.Use(List.of(RAW_MEAT, VEGETABLES), 4));

    @Test
    void halfTheInputMakesHalfADay() {
        assertEquals(0.5, ConverterInputs.share(COOK, 1, Map.of(MUTTON, 1, CARROT, 1, STONE, 9), GOODS));
    }

    @Test
    void moreWorkersNeedMore() {
        assertEquals(0.25, ConverterInputs.share(COOK, 2, Map.of(BEEF, 2), GOODS));
    }

    @Test
    void plentyIsAFullDay() {
        assertEquals(1.0, ConverterInputs.share(COOK, 1, Map.of(MUTTON, 40), GOODS));
    }

    @Test
    void noUsesIsAFullDay() {
        assertEquals(1.0, ConverterInputs.share(List.of(), 3, Map.of(), GOODS));
    }

    @Test
    void picksTakeTheBiggestPilesFirst() {
        assertEquals(Map.of(MUTTON, 3, CARROT, 1), ConverterInputs.picks(4, List.of(RAW_MEAT, VEGETABLES),
                Map.of(MUTTON, 3, CARROT, 2, BEEF, 1, STONE, 50), GOODS));
    }

    @Test
    void picksNeverTakeMoreThanIsThere() {
        assertEquals(Map.of(BEEF, 2), ConverterInputs.picks(4, List.of(RAW_MEAT), Map.of(BEEF, 2), GOODS));
    }

    @Test
    void aHunterFeedsACookButAWoodcutterDoesNot() {
        assertTrue(ConverterInputs.feeds(new JobOutput(Map.of(MUTTON, 2), 5), COOK, GOODS));
        assertFalse(ConverterInputs.feeds(new JobOutput(Map.of(Identifier.ofVanilla("oak_log"), 6), 4), COOK, GOODS));
    }
}

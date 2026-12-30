package net.sevenstars.middleearth.features.world.settlement;

import com.mojang.serialization.JsonOps;
import net.minecraft.util.Identifier;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SettlementNeedsPerHeadTest {
    private static final Identifier EREBOR = Identifier.of("middle-earth", "longbeards.erebor");
    private static final Identifier HALL = Identifier.of("middle-earth", "longbeards_hall");
    private static final Identifier FOOD = Identifier.of("middle-earth", "goods/food");
    private static final Identifier FUEL = Identifier.of("middle-earth", "goods/fuel");
    private static final Identifier STONE = Identifier.of("middle-earth", "goods/stone");
    private static final Identifier TIMBER = Identifier.of("middle-earth", "goods/timber");
    private static final SettlementType TYPE = type(
            List.of(Map.of(), Map.of(FUEL, 3, TIMBER, 2, STONE, 4)),
            Map.of(FOOD, 1.0, STONE, 0.2, TIMBER, 0.1));

    @Test
    void aSmallGarrisonNeedsOnlyWhatItsResidentsUse() {
        assertEquals(Map.of(FOOD, 3, STONE, 1, TIMBER, 1), TYPE.needsAt(0, 3));
    }

    @Test
    void aShareThatWorksOutWholeIsNotRoundedUp() {
        assertEquals(3, TYPE.needsAt(0, 15).get(STONE));
    }

    @Test
    void aStageNeverNeedsLessThanItsOwnList() {
        assertEquals(Map.of(FOOD, 15, FUEL, 3, TIMBER, 2, STONE, 4), TYPE.needsAt(1, 15));
    }

    @Test
    void sharesOutgrowTheStageList() {
        assertEquals(Map.of(FOOD, 64, FUEL, 3, TIMBER, 7, STONE, 13), TYPE.needsAt(1, 64));
    }

    @Test
    void noResidentsLeaveOnlyTheStageList() {
        assertEquals(Map.of(FOOD, 0, FUEL, 3, TIMBER, 2, STONE, 4), TYPE.needsAt(1, 0));
    }

    @Test
    void everyGoodThatCanBeNeededIsListedWhateverTheResidents() {
        assertEquals(Set.of(FOOD, STONE, TIMBER), TYPE.needTags(0));
        assertEquals(Set.of(FOOD, FUEL, STONE, TIMBER), TYPE.needTags(1));
    }

    @Test
    void perHeadRatesSurviveARoundTrip() {
        var json = SettlementType.CODEC.encodeStart(JsonOps.INSTANCE, TYPE).getOrThrow();
        assertEquals(TYPE.needsPerHead(), SettlementType.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow().needsPerHead());
    }

    @Test
    void aNegativeRateIsRefused() {
        var json = SettlementType.CODEC.encodeStart(JsonOps.INSTANCE, TYPE).getOrThrow().getAsJsonObject();
        json.getAsJsonObject("needs_per_head").addProperty(FOOD.toString(), -1.0);
        assertTrue(SettlementType.CODEC.parse(JsonOps.INSTANCE, json).isError());
    }

    private static SettlementType type(List<Map<Identifier, Integer>> needs, Map<Identifier, Double> perHead) {
        return new SettlementType(EREBOR, SettlementType.Kind.SETTLEMENT, List.of(HALL), List.of(), Optional.empty(), List.of(),
                SettlementType.NameParts.NONE, Map.of(), List.of(), Map.of(), List.of(), Map.of(), needs, Map.of(), perHead);
    }
}

package net.sevenstars.middleearth.features.npcs.routine;

import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.sevenstars.middleearth.features.world.settlement.Demand;
import net.sevenstars.middleearth.features.world.settlement.HerdBook;
import net.sevenstars.middleearth.features.world.settlement.SettlementNeeds;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The hunt_yields file format and how a kill's goods are matched against the demand board. No game classes are loaded.
class HuntYieldsTest {
    private static final Identifier BEEF = Identifier.ofVanilla("beef");
    private static final Identifier LEATHER = Identifier.ofVanilla("leather");
    private static final Identifier BONE = Identifier.ofVanilla("bone");
    private static final Identifier FOOD = Identifier.of("middle-earth", "goods/food");
    private static final Identifier HIDE = Identifier.of("middle-earth", "goods/hide");
    private static final Identifier FUEL = Identifier.of("middle-earth", "goods/fuel");
    private static final int ROLLS = 1000;
    private static final double EPSILON = 1e-9;

    private static final SettlementNeeds.Goods TAGS = (item, tag) -> Map.of(
            FOOD, Set.of(BEEF),
            HIDE, Set.of(LEATHER)).getOrDefault(tag, Set.of()).contains(item);

    private static DataResult<HuntYields.Entry> parse(String json) {
        return HuntYields.Entry.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json));
    }

    private static Demand demand(Demand.Kind kind, Optional<Identifier> goods) {
        return new Demand(kind, goods, 4, BlockPos.ORIGIN, "test", 0, 0);
    }

    @Test
    void aCowFileReadsInOrder() {
        HuntYields.Entry entry = parse("""
                {"entity": "minecraft:cow", "yields": [{"item": "minecraft:beef", "count": 3}, {"item": "minecraft:leather", "count": 2},
                 {"item": "minecraft:bone", "count": 1}]}""").getOrThrow();
        assertEquals(Identifier.ofVanilla("cow"), entry.entity());
        assertEquals(List.of(new HuntYields.Yield(BEEF, 3), new HuntYields.Yield(LEATHER, 2), new HuntYields.Yield(BONE, 1)), entry.yields());
    }

    @Test
    void badFilesAreRejected() {
        assertTrue(parse("{\"entity\": \"minecraft:cow\", \"yields\": [{\"item\": \"minecraft:beef\", \"count\": 0}]}").isError(), "a count of 0");
        assertTrue(parse("{\"entity\": \"minecraft:cow\", \"yields\": [{\"item\": \"minecraft:beef\", \"count\": 65}]}").isError(), "a count over a stack");
        assertTrue(parse("{\"entity\": \"minecraft:cow\", \"yields\": []}").isError(), "no yields");
        assertTrue(parse("{\"yields\": [{\"item\": \"minecraft:beef\", \"count\": 1}]}").isError(), "no entity");
        String five = "{\"item\": \"minecraft:beef\", \"count\": 1},".repeat(HuntYields.MAX_YIELDS) + "{\"item\": \"minecraft:bone\", \"count\": 1}";
        assertTrue(parse("{\"entity\": \"minecraft:cow\", \"yields\": [" + five + "]}").isError(), "more yields than the cap");
    }

    @Test
    void eachOpenDemandCountsOnce() {
        List<Demand> open = List.of(demand(Demand.Kind.FOOD, Optional.of(FOOD)), demand(Demand.Kind.INPUT, Optional.of(HIDE)),
                demand(Demand.Kind.INPUT, Optional.of(FUEL)), demand(Demand.Kind.TOOL, Optional.of(FOOD)), demand(Demand.Kind.STORAGE, Optional.empty()));
        assertEquals(2, HerdBook.demandScore(List.of(BEEF, LEATHER, BONE), open, TAGS), "food and hide, not fuel, a tool or storage");
        assertEquals(1, HerdBook.demandScore(List.of(BEEF), open, TAGS), "meat alone fills the food demand");
        assertEquals(0, HerdBook.demandScore(List.of(BONE), open, TAGS), "bone is wanted by nobody");
        assertEquals(0, HerdBook.demandScore(List.of(BEEF, LEATHER), List.of(), TAGS), "an empty board");
    }

    @Test
    void aMastersYieldAveragesHalfAgainOnEveryPart() {
        assertEquals(2, HuntYields.masterCount(1, 64, 0.4), "a single item: below a half, one more");
        assertEquals(1, HuntYields.masterCount(1, 64, 0.6), "and above it, none");
        assertEquals(3, HuntYields.masterCount(2, 64, 0.99), "an even count gains its half outright");
        assertEquals(64, HuntYields.masterCount(64, 64, 0.0), "never past a full stack");
        for(int count = 1; count <= 5; count++) {
            int total = 0;
            for(int r = 0; r < ROLLS; r++)
                total += HuntYields.masterCount(count, 64, (r + 0.5) / ROLLS);
            assertEquals(count * HuntYields.MASTER_YIELD, total / (double) ROLLS, EPSILON, "every count averages half as much again");
        }
    }
}

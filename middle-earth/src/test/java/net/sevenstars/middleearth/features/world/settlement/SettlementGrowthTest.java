package net.sevenstars.middleearth.features.world.settlement;

import com.mojang.serialization.JsonOps;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The demand board's merging, cap, rate and expiry; the sustained maths; the trade ledger's offers and matching.
class SettlementGrowthTest {
    private static final Identifier FOOD = Identifier.of("middle-earth", "goods/food");
    private static final Identifier TIMBER = Identifier.of("middle-earth", "goods/timber");
    private static final Identifier BREAD = Identifier.ofVanilla("bread");
    private static final Identifier MUTTON = Identifier.ofVanilla("mutton");
    private static final Identifier LOG = Identifier.ofVanilla("oak_log");
    private static final BlockPos HUB = new BlockPos(0, 64, 0);
    private static final SettlementNeeds.Goods GOODS = (item, tag) -> tag.equals(FOOD) ? Set.of(BREAD, MUTTON).contains(item)
            : tag.equals(TIMBER) && item.equals(LOG);

    private static int priority(Demand.Kind kind) {
        return kind.ordinal();
    }

    @Test
    void postsMergeUpToTheNeed() {
        DemandBoard board = new DemandBoard();
        assertTrue(board.post(Demand.Kind.TIMBER, Optional.of(TIMBER), 4, 10, HUB, "miner", 0, SettlementGrowthTest::priority));
        assertTrue(board.post(Demand.Kind.TIMBER, Optional.of(TIMBER), 4, 10, HUB, "miner", 5, SettlementGrowthTest::priority));
        assertTrue(board.post(Demand.Kind.TIMBER, Optional.of(TIMBER), 4, 10, HUB, "miner", 9, SettlementGrowthTest::priority));
        assertEquals(1, board.size(), "the same kind, goods and place make one demand");
        Demand demand = board.byPriority(SettlementGrowthTest::priority).getFirst();
        assertEquals(10, demand.amount(), "never past the need");
        assertEquals(0, demand.posted(), "first posted");
        assertEquals(9, demand.refreshed(), "refreshed by each merge");
    }

    @Test
    void aPosterWaitsBetweenNewDemandsOfAKind() {
        DemandBoard board = new DemandBoard();
        assertTrue(board.post(Demand.Kind.TOOL, Optional.of(LOG), 1, 1, HUB, "miner", 0, SettlementGrowthTest::priority));
        assertFalse(board.post(Demand.Kind.TOOL, Optional.of(BREAD), 1, 1, HUB, "miner", 100, SettlementGrowthTest::priority),
                "a second tool demand within 200 ticks is refused");
        assertTrue(board.post(Demand.Kind.TOOL, Optional.of(BREAD), 1, 1, HUB, "miner", DemandBoard.POST_GAP, SettlementGrowthTest::priority));
        assertEquals(2, board.size());
    }

    @Test
    void aFullBoardDropsTheLowestPriorityOldest() {
        DemandBoard board = new DemandBoard();
        for (int i = 0; i < DemandBoard.CAP; i++)
            board.post(Demand.Kind.ROOM, Optional.empty(), 1, 1, new BlockPos(i, 0, 0), "builder" + i, i, SettlementGrowthTest::priority);
        board.post(Demand.Kind.FOOD, Optional.of(FOOD), 3, 3, HUB, "needs", 100, SettlementGrowthTest::priority);
        assertEquals(DemandBoard.CAP, board.size(), "never past the cap");
        List<Demand> left = board.byPriority(SettlementGrowthTest::priority);
        assertEquals(Demand.Kind.FOOD, left.getFirst().kind(), "the new food demand stays");
        assertFalse(left.stream().anyMatch(d -> d.place().equals(new BlockPos(0, 0, 0))), "the oldest room demand went");
    }

    @Test
    void unrefreshedDemandsExpire() {
        DemandBoard board = new DemandBoard();
        board.post(Demand.Kind.FUEL, Optional.of(LOG), 2, 2, HUB, "smith", 0, SettlementGrowthTest::priority);
        board.post(Demand.Kind.FOOD, Optional.of(FOOD), 2, 2, HUB, "needs", 0, SettlementGrowthTest::priority);
        assertEquals(1, board.expire(1000, kind -> kind == Demand.Kind.FUEL ? 500 : 5000), "only the fuel demand is past its expiry");
        assertEquals(Demand.Kind.FOOD, board.byPriority(SettlementGrowthTest::priority).getFirst().kind());
    }

    @Test
    void theBoardSavesAndLoads() {
        DemandBoard board = new DemandBoard();
        board.post(Demand.Kind.INPUT, Optional.of(TIMBER), 5, 8, HUB, "needs", 24_000, SettlementGrowthTest::priority);
        board.post(Demand.Kind.STORAGE, Optional.empty(), 1, 1, HUB.up(), "miner", 24_010, SettlementGrowthTest::priority);
        var saved = DemandBoard.CODEC.encodeStart(JsonOps.INSTANCE, board).getOrThrow();
        assertEquals(board, DemandBoard.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow());
    }

    @Test
    void sustainedShortAndStarving() {
        assertEquals(SettlementNeeds.Status.SUSTAINED, SettlementNeeds.status(4, 12, 3, 0), "made what three days used");
        assertEquals(SettlementNeeds.Status.SHORT, SettlementNeeds.status(4, 11, 3, 5), "a little short, stores left");
        assertEquals(SettlementNeeds.Status.STARVING, SettlementNeeds.status(4, 11, 3, 0), "short and empty");
        assertEquals(SettlementNeeds.Status.STARVING, SettlementNeeds.status(4, 0, 0, 0), "nothing made yet, nothing stored");
        assertEquals(SettlementNeeds.Status.SUSTAINED, SettlementNeeds.status(0, 0, 0, 0), "no need at all");
        assertEquals(7, SettlementNeeds.stored(Map.of(BREAD, 3, MUTTON, 4, LOG, 9), FOOD, GOODS));
    }

    @Test
    void offersKeepTwoDaysOfNeedBackFromTheBiggestPiles() {
        UUID seller = UUID.randomUUID();
        List<TradeLedger.Offer> offers = TradeLedger.offers(seller, Map.of(BREAD, 10, MUTTON, 3, LOG, 5), Map.of(FOOD, 4), 2, GOODS);
        assertEquals(List.of(new TradeLedger.Offer(seller, BREAD, 2), new TradeLedger.Offer(seller, LOG, 5), new TradeLedger.Offer(seller, MUTTON, 3)),
                offers, "8 food kept from the bread; mutton and logs are not needed");
    }

    @Test
    void wantsAreMetInPriorityOrderWithinTheBudget() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        List<TradeLedger.Offer> offers = List.of(new TradeLedger.Offer(a, BREAD, 3), new TradeLedger.Offer(b, MUTTON, 6), new TradeLedger.Offer(a, LOG, 20));
        List<TradeLedger.Want> wants = List.of(new TradeLedger.Want(TIMBER, 10, 6), new TradeLedger.Want(FOOD, 8, 1));
        List<TradeLedger.Trade> trades = TradeLedger.settle(wants, offers, 20, (item, goods) -> item.equals(goods) || GOODS.isIn(item, goods),
                (seller, item) -> item.equals(LOG) ? 0.5 : 2.0);
        assertEquals(3, trades.size());
        assertEquals(MUTTON, trades.get(0).item(), "food first, from the biggest pile");
        assertEquals(6, trades.get(0).count());
        assertEquals(12, trades.get(0).copper());
        assertEquals(BREAD, trades.get(1).item());
        assertEquals(2, trades.get(1).count(), "two more food");
        assertEquals(LOG, trades.get(2).item());
        assertEquals(8, trades.get(2).count(), "what four copper buys at half a copper each");
        assertEquals(20, trades.stream().mapToLong(TradeLedger.Trade::copper).sum(), "never past the treasury");
    }
}

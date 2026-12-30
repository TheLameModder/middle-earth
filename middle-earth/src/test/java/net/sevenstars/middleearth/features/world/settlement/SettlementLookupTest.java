package net.sevenstars.middleearth.features.world.settlement;

import net.sevenstars.middleearth.features.world.settlement.SettlementLookup.Reference;
import net.sevenstars.middleearth.features.world.settlement.SettlementLookup.Result;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How structure references fold into an answer, and when a nest stops waiting for one. */
class SettlementLookupTest {
    private static final Identifier HOLD = Identifier.of("middle-earth", "test_hold");
    private final SettlementRecord hold = new SettlementRecord(UUID.randomUUID(), HOLD, HOLD, "Test", HOLD, SettlementType.Kind.SETTLEMENT, 0,
            BlockPos.ORIGIN, Map.of(), false);

    private static Result fold(Reference... refs) {
        Result result = Result.NONE;
        for (Reference ref : refs)
            result = SettlementLookup.combine(result, ref);
        return result;
    }

    @Test
    void anUnloadedStructureThatCanNeverBeASettlementIsSkipped() {
        Result result = fold(new Reference(false, false, null, null));
        assertTrue(result.known(), "a mineshaft or ruin with an unloaded start doesn't block the answer");
        assertNull(result.record());
    }

    @Test
    void anUnloadedSettlementStartLeavesTheAnswerUnknownWithItsRecordAsLikely() {
        Result result = fold(new Reference(false, false, null, null), new Reference(false, true, null, hold));
        assertFalse(result.known());
        assertSame(hold, result.likely());
        assertTrue(SettlementLookup.shouldWait(result, 0));
    }

    @Test
    void aLoadedStartHoldingTheSpotSettlesItWhateverElseIsUnloaded() {
        Result result = fold(new Reference(false, true, null, null), new Reference(true, true, hold, hold));
        assertTrue(result.known());
        assertSame(hold, result.record());
        assertSame(hold, SettlementLookup.settleWith(result));
    }

    @Test
    void aLoadedStartThatMissesTheSpotDoesNotCount() {
        Result result = fold(new Reference(true, true, null, hold));
        assertTrue(result.known());
        assertNull(result.record());
    }

    @Test
    void aNestStopsWaitingAfterItsTriesAndUsesTheLikelyRecord() {
        Result unknown = fold(new Reference(false, true, null, hold));
        assertTrue(SettlementLookup.shouldWait(unknown, SettlementLookup.WAIT_TRIES - 1));
        assertFalse(SettlementLookup.shouldWait(unknown, SettlementLookup.WAIT_TRIES));
        assertSame(hold, SettlementLookup.settleWith(unknown));
        assertNull(SettlementLookup.settleWith(fold(new Reference(false, true, null, null))), "no record saved yet: spawn as before");
    }
}

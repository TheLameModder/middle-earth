package net.sevenstars.middleearth.features.world.settlement;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The recheck schedule: always within one cycle, on the NPC's own phase, and spread across NPCs loaded together. */
class NpcSettlementLinkTest {
    @Test
    void theNextRecheckFallsWithinOneCycleOnTheNpcsPhase() {
        for (long now : new long[]{0, 1, 5_999, 6_000, 123_457, Long.MAX_VALUE / 4}) {
            for (int id : new int[]{0, 1, 77, 5_999, 6_000, -3, Integer.MAX_VALUE}) {
                long next = NpcSettlementLink.nextRecheck(now, id);
                assertTrue(next > now && next <= now + NpcSettlementLink.RECHECK_TICKS, now + "/" + id);
                assertEquals(Math.floorMod(id, NpcSettlementLink.RECHECK_TICKS), Math.floorMod(next, NpcSettlementLink.RECHECK_TICKS));
            }
        }
    }

    @Test
    void aTownLoadedOnOneTickRechecksOnManyTicks() {
        Set<Long> ticks = new HashSet<>();
        for (int id = 1000; id < 1100; id++)
            ticks.add(NpcSettlementLink.nextRecheck(42_000, id));
        assertEquals(100, ticks.size());
    }
}

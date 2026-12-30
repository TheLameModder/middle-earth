package net.sevenstars.middleearth.features.world.settlement;

import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Deaths waiting on an unloaded start chunk: kept while unknown, applied once when known, handed on when dropped. */
class StaffingRetriesTest {
    private static final BlockPos HOME = new BlockPos(10, 64, 10);
    private static final BlockPos OTHER = new BlockPos(500, 64, 500);

    @Test
    void aDeathWaitsUntilItsSettlementCanBeToldThenCountsOnce() {
        StaffingRetries queue = new StaffingRetries();
        List<StaffingRetries.Pending> dropped = new ArrayList<>();
        queue.add(HOME, "smith", null, 0, dropped::add);
        Set<BlockPos> loaded = new HashSet<>();
        List<String> applied = new ArrayList<>();
        queue.retry(StaffingRetries.RETRY_TICKS, pos -> loaded.contains(pos) ? SettlementLookup.Result.NONE : SettlementLookup.Result.UNKNOWN,
                (result, entry) -> applied.add(entry.key()), dropped::add);
        assertEquals(1, queue.size(), "still waiting while its start chunk is unloaded");
        loaded.add(HOME);
        queue.retry(2 * StaffingRetries.RETRY_TICKS, pos -> loaded.contains(pos) ? SettlementLookup.Result.NONE : SettlementLookup.Result.UNKNOWN,
                (result, entry) -> applied.add(entry.key()), dropped::add);
        assertEquals(List.of("smith"), applied);
        assertEquals(0, queue.size());
    }

    @Test
    void retriesWaitForTheirTimeAndGiveUpAfterADay() {
        StaffingRetries queue = new StaffingRetries();
        List<StaffingRetries.Pending> dropped = new ArrayList<>();
        queue.add(OTHER, "guard", null, 0, dropped::add);
        List<String> applied = new ArrayList<>();
        queue.retry(0, pos -> SettlementLookup.Result.NONE, (result, entry) -> applied.add(entry.key()), dropped::add);
        queue.retry(1, pos -> SettlementLookup.Result.NONE, (result, entry) -> applied.add(entry.key()), dropped::add);
        assertEquals(1, applied.size(), "a second try inside the retry time does nothing");
        queue.add(OTHER, "guard", null, 10, dropped::add);
        queue.retry(10 + StaffingRetries.GIVE_UP_TICKS + StaffingRetries.RETRY_TICKS, pos -> SettlementLookup.Result.UNKNOWN,
                (result, entry) -> applied.add(entry.key()), dropped::add);
        assertEquals(0, queue.size(), "dropped after a day");
        assertEquals(1, applied.size());
        assertEquals(1, dropped.size(), "a death given up is handed on to be settled by its likely record");
    }

    @Test
    void aFullQueueMakesWayForTheNewest() {
        StaffingRetries queue = new StaffingRetries();
        List<StaffingRetries.Pending> dropped = new ArrayList<>();
        for (int i = 0; i < StaffingRetries.CAP; i++)
            assertTrue(queue.add(HOME, "villager", null, i, dropped::add));
        assertFalse(queue.add(OTHER, "smith", null, StaffingRetries.CAP, dropped::add));
        assertEquals(StaffingRetries.CAP, queue.size());
        assertEquals(List.of(0L), dropped.stream().map(StaffingRetries.Pending::since).toList(), "the oldest is handed on, not lost");
    }
}

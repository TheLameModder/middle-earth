package net.sevenstars.middleearth.features.ruinworks.station;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A repair's shortfall: nothing is missing when every input is held in full, only the lacking part of each input is
 * named, inputs not held at all count in full, extra items held change nothing, and the order needed is kept.
 */
class RepairCountTest {
    private static final Map<String, Integer> FORGE_PATCH = ordered("stone_bricks", 6, "clay_ball", 2);

    @Test
    void nothingIsMissingWhenEverythingIsHeld() {
        assertTrue(RepairCount.shortfall(ordered("stone_bricks", 6, "clay_ball", 5, "dirt", 3), FORGE_PATCH).isEmpty());
    }

    @Test
    void onlyWhatIsLackingIsNamed() {
        assertEquals(ordered("clay_ball", 1), RepairCount.shortfall(ordered("stone_bricks", 9, "clay_ball", 1), FORGE_PATCH));
    }

    @Test
    void anInputNotHeldCountsInFullInTheOrderNeeded() {
        Map<String, Integer> missing = RepairCount.shortfall(ordered("clay_ball", 1), FORGE_PATCH);
        assertEquals(ordered("stone_bricks", 6, "clay_ball", 1), missing);
        assertEquals("stone_bricks", missing.keySet().iterator().next());
    }

    private static Map<String, Integer> ordered(Object... pairs) {
        Map<String, Integer> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) map.put((String) pairs[i], (Integer) pairs[i + 1]);
        return map;
    }
}

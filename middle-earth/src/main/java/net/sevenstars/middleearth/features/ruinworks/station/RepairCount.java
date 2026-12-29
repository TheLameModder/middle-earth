package net.sevenstars.middleearth.features.ruinworks.station;

import java.util.LinkedHashMap;
import java.util.Map;

/** The arithmetic of a repair, kept apart from the world: what is still missing from what a player carries. */
public final class RepairCount {
    private RepairCount() {
    }

    /**
     * For each needed key, how many more are wanted than are held, in the order needed; empty when everything is
     * there. A key held but not needed is ignored, and a key needed but not held counts in full.
     */
    public static <K> Map<K, Integer> shortfall(Map<K, Integer> held, Map<K, Integer> needed) {
        Map<K, Integer> missing = new LinkedHashMap<>();
        needed.forEach((key, count) -> {
            int lacking = count - held.getOrDefault(key, 0);
            if (lacking > 0) missing.put(key, lacking);
        });
        return missing;
    }
}

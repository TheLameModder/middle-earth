package net.sevenstars.middleearth.features.world.settlement;

import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What a converter's day takes from the stores. Its workers make in proportion to the scarcest input, so a cook with
 * half its raw food makes half its meals, and the items it takes come from the biggest piles first.
 */
public final class ConverterInputs {
    private ConverterInputs() {}

    /** The share of a full day the stores allow, 0 to 1; a job with no uses always gets a full day. */
    public static double share(List<JobOutput.Use> uses, double workers, Map<Identifier, Integer> stores, SettlementNeeds.Goods goods) {
        if (workers <= 0)
            return 0;
        double share = 1;
        for (JobOutput.Use use : uses) {
            int have = 0;
            for (var entry : stores.entrySet())
                if (inAny(entry.getKey(), use.tags(), goods))
                    have += entry.getValue();
            share = Math.min(share, have / (use.count() * workers));
        }
        return Math.clamp(share, 0.0, 1.0);
    }

    /** count items matching any of the tags, biggest piles first and then by id, never more than the stores hold. */
    public static Map<Identifier, Integer> picks(int count, List<Identifier> tags, Map<Identifier, Integer> stores, SettlementNeeds.Goods goods) {
        List<Map.Entry<Identifier, Integer>> piles = new ArrayList<>();
        for (var entry : stores.entrySet())
            if (entry.getValue() > 0 && inAny(entry.getKey(), tags, goods))
                piles.add(Map.entry(entry.getKey(), entry.getValue()));
        piles.sort(Map.Entry.<Identifier, Integer>comparingByValue(Comparator.reverseOrder())
                .thenComparing(Map.Entry.comparingByKey()));
        Map<Identifier, Integer> taken = new LinkedHashMap<>();
        int left = count;
        for (var pile : piles) {
            if (left <= 0)
                break;
            int take = Math.min(left, pile.getValue());
            taken.put(pile.getKey(), take);
            left -= take;
        }
        return taken;
    }

    /** True when some producer's goods would feed a converter with these uses. */
    public static boolean feeds(JobOutput producer, List<JobOutput.Use> uses, SettlementNeeds.Goods goods) {
        for (JobOutput.Use use : uses) {
            boolean found = false;
            for (Identifier item : producer.items().keySet())
                found |= inAny(item, use.tags(), goods);
            if (!found)
                return false;
        }
        return true;
    }

    private static boolean inAny(Identifier item, List<Identifier> tags, SettlementNeeds.Goods goods) {
        for (Identifier tag : tags)
            if (goods.isIn(item, tag))
                return true;
        return false;
    }
}

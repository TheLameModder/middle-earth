package net.sevenstars.middleearth.features.world.settlement;

import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A faction's trade between its settlements, settled once a day for each buyer. Sellers offer their stock above a
 * few days of their own needs; the buyer wants the goods on its long-unfilled FOOD, TOOL and INPUT demands. Wants are
 * met in priority order from the biggest matching offers, paid for from the buyer's treasury at the seller's price.
 * Pure: the caller moves the goods and the coin.
 */
public final class TradeLedger {
    public record Offer(UUID seller, Identifier item, int count) {}

    /** goods is an item or an item tag id; priority 1 is highest. */
    public record Want(Identifier goods, int count, int priority) {}

    public record Trade(UUID seller, Identifier item, int count, long copper, Want want) {}

    @FunctionalInterface
    public interface Matcher {
        boolean matches(Identifier item, Identifier goods);
    }

    /** Copper for one item from a seller; zero or less means not for sale. */
    @FunctionalInterface
    public interface Pricer {
        double unit(UUID seller, Identifier item);
    }

    private static final double EPSILON = 1e-9;

    private TradeLedger() {}

    /** Stock above offerDays of each need, the biggest piles of a need's goods kept back first. */
    public static List<Offer> offers(UUID seller, Map<Identifier, Integer> stores, Map<Identifier, Integer> needs, int offerDays,
                                     SettlementNeeds.Goods goods) {
        Map<Identifier, Integer> keep = new HashMap<>();
        needs.forEach((tag, perDay) -> keep.put(tag, perDay * offerDays));
        List<Map.Entry<Identifier, Integer>> piles = new ArrayList<>(stores.entrySet());
        piles.sort(Map.Entry.<Identifier, Integer>comparingByValue(Comparator.reverseOrder()).thenComparing(Map.Entry.<Identifier, Integer>comparingByKey()));
        List<Offer> offers = new ArrayList<>();
        for (var pile : piles) {
            int count = pile.getValue();
            for (var need : keep.entrySet())
                if (count > 0 && need.getValue() > 0 && goods.isIn(pile.getKey(), need.getKey())) {
                    int kept = Math.min(count, need.getValue());
                    need.setValue(need.getValue() - kept);
                    count -= kept;
                }
            if (count > 0)
                offers.add(new Offer(seller, pile.getKey(), count));
        }
        return offers;
    }

    /** Meets the wants from the offers within the budget; offers are not changed. */
    public static List<Trade> settle(List<Want> wants, List<Offer> offers, long budget, Matcher matcher, Pricer pricer) {
        List<Want> ordered = new ArrayList<>(wants);
        ordered.sort(Comparator.comparingInt(Want::priority));
        List<Offer> left = new ArrayList<>(offers);
        left.sort(Comparator.comparingInt(Offer::count).reversed());
        List<Trade> trades = new ArrayList<>();
        for (Want want : ordered) {
            int needed = want.count();
            for (int i = 0; i < left.size() && needed > 0 && budget > 0; i++) {
                Offer offer = left.get(i);
                double unit = pricer.unit(offer.seller(), offer.item());
                if (offer.count() <= 0 || unit <= 0 || !matcher.matches(offer.item(), want.goods()))
                    continue;
                int count = (int) Math.min(Math.min(needed, offer.count()), Math.floor(budget / unit + EPSILON));
                if (count <= 0)
                    continue;
                long copper = Math.max(1, (long) Math.ceil(unit * count - EPSILON));
                trades.add(new Trade(offer.seller(), offer.item(), count, copper, want));
                left.set(i, new Offer(offer.seller(), offer.item(), offer.count() - count));
                needed -= count;
                budget -= copper;
            }
        }
        return trades;
    }
}

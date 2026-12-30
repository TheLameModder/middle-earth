package net.sevenstars.middleearth.features.world.settlement;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The settlement's work in progress, saved with its economy: the fractions of goods its residents have half-made,
 * the stacks (items with components) still to be put in its chests, what each need's goods it made over the last
 * DAYS days, how many days in a row it has been prosperous, its demand board and its hunters' herd book. Every part is bounded.
 */
public final class SettlementWork {
    /** Days of production the sustained check looks back over. */
    public static final int DAYS = 3;
    /** Stacks waiting for the chests; past this the oldest are dropped, as a full chest would. */
    public static final int MAX_LOTS = 64;
    // Sums of fractions land a hair under a whole number, as 0.2 + 0.4 + 0.4
    private static final double EPSILON = 1e-9;

    /** A stack waiting to be put in the chests: one item with its components, and how many. */
    public record Lot(ItemStack stack, int count) {
        static final Codec<Lot> CODEC = RecordCodecBuilder.create(i -> i.group(
                // Lazy, so a record can be made in unit tests without the item registry
                Codec.lazyInitialized(() -> ItemStack.CODEC).fieldOf("stack").forGetter(Lot::stack),
                Codec.INT.fieldOf("count").forGetter(Lot::count)
        ).apply(i, Lot::new));
    }

    public static final Codec<SettlementWork> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("remainders", Map.of()).forGetter(w -> w.remainders),
            Lot.CODEC.listOf().optionalFieldOf("lots", List.of()).forGetter(w -> w.lots),
            Codec.unboundedMap(Identifier.CODEC, Codec.INT.listOf()).optionalFieldOf("made", Map.of()).forGetter(w -> w.made),
            Codec.INT.optionalFieldOf("prosperous_days", 0).forGetter(w -> w.prosperousDays),
            DemandBoard.CODEC.optionalFieldOf("demands").forGetter(w -> Optional.of(w.demands)),
            HerdBook.CODEC.optionalFieldOf("herds").forGetter(w -> Optional.of(w.herds).filter(book -> !book.isEmpty()))
    ).apply(i, (remainders, lots, made, days, demands, herds) -> new SettlementWork(remainders, lots, made, days, demands.orElseGet(DemandBoard::new),
            herds.orElseGet(HerdBook::new))));

    private final Map<String, Double> remainders = new HashMap<>();
    private final List<Lot> lots = new ArrayList<>();
    private final Map<Identifier, List<Integer>> made = new HashMap<>();
    private int prosperousDays;
    private final DemandBoard demands;
    private final HerdBook herds;

    public SettlementWork() {
        this(Map.of(), List.of(), Map.of(), 0, new DemandBoard(), new HerdBook());
    }

    private SettlementWork(Map<String, Double> remainders, List<Lot> lots, Map<Identifier, List<Integer>> made, int prosperousDays,
                           DemandBoard demands, HerdBook herds) {
        this.remainders.putAll(remainders);
        this.lots.addAll(lots.subList(Math.max(0, lots.size() - MAX_LOTS), lots.size()));
        made.forEach((need, days) -> this.made.put(need, new ArrayList<>(days.subList(0, Math.min(days.size(), DAYS)))));
        this.prosperousDays = prosperousDays;
        this.demands = demands;
        this.herds = herds;
    }

    /**
     * Adds a day's share of goods to what is half-made under this key and returns the whole items finished, keeping
     * the fraction for the next day, so small settlements still produce over time.
     */
    public int finish(String key, double amount) {
        double total = remainders.getOrDefault(key, 0.0) + amount;
        int whole = (int) Math.floor(total + EPSILON);
        double left = total - whole;
        if (left > EPSILON)
            remainders.put(key, left);
        else
            remainders.remove(key);
        return whole;
    }

    /** Forgets half-made goods under keys no longer made, so the map only holds what the settlement makes. */
    public void keepRemainders(Set<String> keys) {
        remainders.keySet().retainAll(keys);
    }

    public void addLot(ItemStack stack, int count) {
        if (count <= 0 || stack.isEmpty())
            return;
        for (int i = 0; i < lots.size(); i++) {
            Lot lot = lots.get(i);
            if (ItemStack.areItemsAndComponentsEqual(lot.stack(), stack)) {
                lots.set(i, new Lot(lot.stack(), lot.count() + count));
                return;
            }
        }
        if (lots.size() >= MAX_LOTS)
            lots.removeFirst();
        lots.add(new Lot(stack.copyWithCount(1), count));
    }

    public List<Lot> lots() {
        return lots;
    }

    /** Starts a new day in the production window. */
    public void newDay(Set<Identifier> needs) {
        made.keySet().retainAll(needs);
        for (Identifier need : needs) {
            List<Integer> days = made.computeIfAbsent(need, n -> new ArrayList<>());
            days.addFirst(0);
            while (days.size() > DAYS)
                days.removeLast();
        }
    }

    public void made(Identifier need, int count) {
        List<Integer> days = made.get(need);
        if (days != null && !days.isEmpty())
            days.set(0, days.getFirst() + count);
    }

    /** What the need's goods came to over the window, and over how many days it has run. */
    public int madeOver(Identifier need) {
        int total = 0;
        for (int day : made.getOrDefault(need, List.of()))
            total += day;
        return total;
    }

    public int daysTracked(Identifier need) {
        return made.getOrDefault(need, List.of()).size();
    }

    public int prosperousDays() {
        return prosperousDays;
    }

    public void setProsperousDays(int days) {
        this.prosperousDays = days;
    }

    public DemandBoard demands() {
        return demands;
    }

    public HerdBook herds() {
        return herds;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof SettlementWork w && remainders.equals(w.remainders) && lotsEqual(lots, w.lots) && made.equals(w.made)
                && prosperousDays == w.prosperousDays && demands.equals(w.demands) && herds.equals(w.herds);
    }

    private static boolean lotsEqual(List<Lot> a, List<Lot> b) {
        if (a.size() != b.size())
            return false;
        for (int i = 0; i < a.size(); i++)
            if (a.get(i).count() != b.get(i).count() || !ItemStack.areItemsAndComponentsEqual(a.get(i).stack(), b.get(i).stack()))
                return false;
        return true;
    }

    @Override
    public int hashCode() {
        return remainders.hashCode() * 31 + prosperousDays;
    }
}

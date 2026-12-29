package net.sevenstars.middleearth.features.world.settlement;

import com.mojang.serialization.Codec;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import java.util.function.ToLongFunction;

/**
 * A settlement's open demands: blocked workers post, the workers able to fill them read them, highest priority first.
 * A post matching an open demand merges into it. The board holds at most CAP demands: when full, the lowest-priority,
 * oldest one goes. Demands not refreshed within the expiry are dropped. Server thread only.
 */
public final class DemandBoard {
    public static final int CAP = 64;
    /** A poster posts a kind at most once in this many ticks; posting again sooner only refreshes. */
    public static final long POST_GAP = 200;

    public static final Codec<DemandBoard> CODEC = Demand.CODEC.listOf().xmap(DemandBoard::new, board -> List.copyOf(board.open));

    private final List<Demand> open;
    // Not saved: after a restart the first post of each kind simply goes through
    private final Map<String, Long> lastPost = new HashMap<>();

    public DemandBoard() {
        this(List.of());
    }

    private DemandBoard(List<Demand> demands) {
        this.open = new ArrayList<>(demands.subList(0, Math.min(demands.size(), CAP)));
    }

    /**
     * Posts or merges a demand of up to {@code need}; a merge adds to the amount, never past need, and refreshes it.
     * Returns false if the poster posted this kind too recently and nothing matched to refresh.
     */
    public boolean post(Demand.Kind kind, Optional<Identifier> goods, int amount, int need, BlockPos place, String poster, long now,
                        ToIntFunction<Demand.Kind> priority) {
        for (int i = 0; i < open.size(); i++) {
            Demand d = open.get(i);
            if (d.sameAs(kind, goods, place)) {
                open.set(i, new Demand(kind, goods, Math.max(d.amount(), Math.min(need, d.amount() + amount)), place, d.poster(), d.posted(), now));
                return true;
            }
        }
        String key = poster + "/" + kind.asString();
        Long last = lastPost.get(key);
        if (last != null && now - last < POST_GAP)
            return false;
        lastPost.put(key, now);
        if (open.size() >= CAP)
            open.remove(weakest(priority));
        open.add(new Demand(kind, goods, Math.min(amount, need), place, poster, now, now));
        return true;
    }

    /** Drops demands not refreshed within their kind's expiry, in ticks; returns how many went. */
    public int expire(long now, ToLongFunction<Demand.Kind> expiry) {
        int before = open.size();
        open.removeIf(d -> now - d.refreshed() > expiry.applyAsLong(d.kind()));
        return before - open.size();
    }

    /** Closes every demand the test says is filled; returns how many closed. */
    public int close(Predicate<Demand> filled) {
        int before = open.size();
        open.removeIf(filled);
        return before - open.size();
    }

    /** The open demands, highest priority first, oldest first within a priority. */
    public List<Demand> byPriority(ToIntFunction<Demand.Kind> priority) {
        List<Demand> sorted = new ArrayList<>(open);
        sorted.sort(order(priority));
        return sorted;
    }

    /** Open demands of a kind that have been waiting at least {@code age} ticks. */
    public List<Demand> waiting(Demand.Kind kind, long now, long age) {
        List<Demand> found = new ArrayList<>();
        for (Demand d : open)
            if (d.kind() == kind && now - d.posted() >= age)
                found.add(d);
        return found;
    }

    public @Nullable Demand find(Demand.Kind kind, Optional<Identifier> goods, BlockPos place) {
        for (Demand d : open)
            if (d.sameAs(kind, goods, place))
                return d;
        return null;
    }

    public void replace(Demand old, Demand updated) {
        int at = open.indexOf(old);
        if (at >= 0)
            open.set(at, updated);
    }

    public void remove(Demand demand) {
        open.remove(demand);
    }

    public int size() {
        return open.size();
    }

    // The lowest priority, and the oldest among those
    private int weakest(ToIntFunction<Demand.Kind> priority) {
        int weakest = 0;
        for (int i = 1; i < open.size(); i++) {
            Demand d = open.get(i), w = open.get(weakest);
            int byPriority = Integer.compare(priority.applyAsInt(d.kind()), priority.applyAsInt(w.kind()));
            if (byPriority > 0 || byPriority == 0 && d.posted() < w.posted())
                weakest = i;
        }
        return weakest;
    }

    private static Comparator<Demand> order(ToIntFunction<Demand.Kind> priority) {
        return Comparator.<Demand>comparingInt(d -> priority.applyAsInt(d.kind())).thenComparingLong(Demand::posted);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof DemandBoard b && open.equals(b.open);
    }

    @Override
    public int hashCode() {
        return open.hashCode();
    }
}

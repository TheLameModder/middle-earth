package net.sevenstars.middleearth.features.world.settlement;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Whether a settlement keeps itself going. For each goods tag its stage needs, production over the last
 * SettlementWork.DAYS unattended days is set against the use: sustained when it covers it, else short while the
 * stores still hold some and starving once they are empty. Each day a need below one day's stock posts a demand
 * (FOOD for food, INPUT otherwise), closed again once the stock is back. A stage-up needs prosperity held at the
 * rules' level for some days and every need sustained: food, fuel, timber and stone, and the industries' inputs.
 * The growth quest that then raises the stage comes later.
 */
public final class SettlementNeeds {
    public static final Identifier FOOD = Identifier.of("middle-earth", "goods/food");
    /** Demands the needs pass posts carry this poster, so it can close them. */
    public static final String POSTER = "needs";

    public enum Status { SUSTAINED, SHORT, STARVING }

    public record Need(Identifier goods, int perDay, int made, int days, int stored, Status status) {}

    /** Whether an item is in a goods tag; the registry in game, a plain map in tests. */
    @FunctionalInterface
    public interface Goods {
        boolean isIn(Identifier item, Identifier tag);
    }

    /** goods/food is anything edible, as eating counts it; every other goods id is an item tag. */
    public static final Goods REGISTRY = (item, tag) -> Registries.ITEM.getEntry(item)
            .map(entry -> tag.equals(FOOD) ? entry.value().getComponents().contains(DataComponentTypes.FOOD) : entry.isIn(TagKey.of(RegistryKeys.ITEM, tag)))
            .orElse(false);

    private SettlementNeeds() {}

    public static List<Need> check(SettlementRecord record, @Nullable SettlementType type, SettlementEconomy economy, Goods goods) {
        List<Need> found = new ArrayList<>();
        if (type == null)
            return found;
        for (var need : type.needsAt(record.stage(), record.residentCount()).entrySet()) {
            Identifier tag = need.getKey();
            int perDay = need.getValue();
            int made = economy.work.madeOver(tag);
            int days = economy.work.daysTracked(tag);
            int stored = stored(economy.stores, tag, goods);
            found.add(new Need(tag, perDay, made, days, stored, status(perDay, made, days, stored)));
        }
        return found;
    }

    public static Status status(int perDay, int made, int days, int stored) {
        if (perDay <= 0 || days > 0 && made >= perDay * days)
            return Status.SUSTAINED;
        return stored > 0 ? Status.SHORT : Status.STARVING;
    }

    public static int stored(Map<Identifier, Integer> stores, Identifier tag, Goods goods) {
        int total = 0;
        for (var entry : stores.entrySet())
            if (entry.getValue() > 0 && goods.isIn(entry.getKey(), tag))
                total += entry.getValue();
        return total;
    }

    /** The stage's needs an item counts toward: logs are both fuel and timber. */
    public static List<Identifier> needsOf(Identifier item, @Nullable SettlementType type, int stage, Goods goods) {
        List<Identifier> found = new ArrayList<>();
        if (type != null)
            for (Identifier tag : type.needTags(stage))
                if (goods.isIn(item, tag))
                    found.add(tag);
        return found;
    }

    /** Posts a demand for each need below one day's stock and closes the needs pass's demands that are covered again. */
    public static void postDemands(SettlementRecord record, List<Need> needs, SettlementRules.Growth growth, long now) {
        DemandBoard board = record.economy().work.demands();
        board.close(demand -> POSTER.equals(demand.poster()) && demand.goods().map(goods -> covered(needs, goods)).orElse(true));
        for (Need need : needs)
            if (need.stored() < need.perDay()) {
                Demand.Kind kind = need.goods().equals(FOOD) ? Demand.Kind.FOOD : Demand.Kind.INPUT;
                int wanted = need.perDay() - need.stored();
                board.post(kind, Optional.of(need.goods()), wanted, wanted, record.center(), POSTER, now, growth::priority);
            }
    }

    // A tag no longer needed counts as covered, so its demand closes
    private static boolean covered(List<Need> needs, Identifier goods) {
        for (Need need : needs)
            if (need.goods().equals(goods))
                return need.stored() >= need.perDay();
        return true;
    }

    /** What still stands between the settlement and its next stage; empty when only the growth quest is left. */
    public static List<String> stageUpMissing(SettlementRecord record, SettlementRules.Growth growth, int prosperousDays, List<Need> needs) {
        List<String> missing = new ArrayList<>();
        if (record.stage() >= SettlementType.STAGES - 1) {
            missing.add("already at the last stage");
            return missing;
        }
        if (prosperousDays < growth.stageDays())
            missing.add("prosperity " + growth.stageProsperity() + " for " + prosperousDays + " of " + growth.stageDays() + " days");
        for (Need need : needs)
            if (need.status() != Status.SUSTAINED)
                missing.add(need.goods().getPath() + " " + need.status().name().toLowerCase(Locale.ROOT));
        return missing;
    }
}

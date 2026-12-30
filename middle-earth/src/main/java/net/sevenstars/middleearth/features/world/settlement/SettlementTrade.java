package net.sevenstars.middleearth.features.world.settlement;

import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.features.world.economy.ItemValues;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;

/**
 * The settlement's side of its faction's trade ledger, after its day: demands of kinds that go to import, once unfilled
 * for long enough, are bought from the faction's other settlements whose records are loaded. Goods move between the
 * store copies (StoreSync carries them into chests) and coin between the treasuries, at base value times the faction's
 * cheap or dear list. A player-stewarded settlement neither buys nor sells until its steward switches trade on.
 * Pact allies and caravans come with the Merchant.
 */
public final class SettlementTrade {
    private SettlementTrade() {}

    public static void trade(ServerWorld world, SettlementRecord buyer, long now) {
        SettlementEconomy economy = buyer.economy();
        if (!trades(buyer) || economy.treasury <= 0)
            return;
        SettlementRules rules = SettlementRules.get(world.getServer());
        Map<TradeLedger.Want, Demand> wants = wants(economy.work.demands(), rules.growth(), now);
        if (wants.isEmpty())
            return;
        Map<UUID, SettlementRecord> sellers = new HashMap<>();
        List<TradeLedger.Offer> offers = new ArrayList<>();
        // Sorted, so the same stores always trade the same way
        for (UUID id : new TreeSet<>(Settlements.ids(world))) {
            SettlementRecord seller = Settlements.get(world, id);
            if (seller == null || id.equals(buyer.id()) || !trades(seller) || !seller.faction().equals(buyer.faction()))
                continue;
            SettlementType type = Settlements.typeOf(world.getServer(), seller);
            sellers.put(id, seller);
            Map<Identifier, Integer> needs = type == null ? Map.of() : type.needsAt(seller.stage(), seller.residentCount());
            offers.addAll(TradeLedger.offers(id, seller.economy().stores, needs,
                    rules.growth().offerDays(), SettlementNeeds.REGISTRY));
        }
        ItemValues values = ItemValues.get();
        List<TradeLedger.Trade> trades = TradeLedger.settle(new ArrayList<>(wants.keySet()), offers, economy.treasury,
                (item, goods) -> item.equals(goods) || SettlementNeeds.REGISTRY.isIn(item, goods),
                (seller, item) -> unit(values, rules.pricing(), sellers.get(seller), item));
        for (TradeLedger.Trade trade : trades) {
            SettlementRecord seller = sellers.get(trade.seller());
            seller.economy().change(trade.item(), -trade.count());
            seller.economy().treasury += trade.copper();
            economy.change(trade.item(), trade.count());
            economy.treasury -= trade.copper();
            fill(economy.work.demands(), wants.get(trade.want()), trade.count());
            Settlements.markChanged(world, seller);
        }
    }

    /** NPC-run settlements trade; a player-stewarded one only once its steward has switched trade on. */
    public static boolean trades(SettlementRecord record) {
        SettlementEconomy economy = record.economy();
        return economy != null && record.kind() == SettlementType.Kind.SETTLEMENT && (!record.hasPlayerSteward() || economy.stewardTrade);
    }

    // Each open demand once; fills reduce the live demand, found again by its place in the board
    private static Map<TradeLedger.Want, Demand> wants(DemandBoard board, SettlementRules.Growth growth, long now) {
        Map<TradeLedger.Want, Demand> wants = new IdentityHashMap<>();
        for (Demand.Kind kind : Demand.Kind.values()) {
            SettlementRules.Growth.Kind data = growth.kind(kind);
            if (data.importDays() <= 0)
                continue;
            for (Demand demand : board.waiting(kind, now, data.importDays() * (long) TickScheduler.DAY_TICKS))
                demand.goods().ifPresent(goods -> wants.put(new TradeLedger.Want(goods, demand.amount(), data.priority()), demand));
        }
        return wants;
    }

    private static void fill(DemandBoard board, Demand demand, int count) {
        Demand live = board.find(demand.kind(), demand.goods(), demand.place());
        if (live == null)
            return;
        if (live.amount() <= count)
            board.remove(live);
        else
            board.replace(live, new Demand(live.kind(), live.goods(), live.amount() - count, live.place(), live.poster(), live.posted(), live.refreshed()));
    }

    private static double unit(ItemValues values, SettlementRules.Pricing pricing, SettlementRecord seller, Identifier id) {
        if (seller == null || !Registries.ITEM.containsId(id))
            return 0;
        Item item = Registries.ITEM.get(id);
        if (!values.tradable(item))
            return 0;
        ItemValues.Lists lists = values.lists(seller.faction());
        double faction = (lists.cheap().contains(item) ? pricing.cheap() : 1.0) * (lists.dear().contains(item) ? pricing.dear() : 1.0);
        return values.value(item).orElse(0) * faction;
    }
}

package net.sevenstars.middleearth.datageneration.providers.loot;

import net.minecraft.item.Items;
import net.minecraft.loot.LootTable;
import net.minecraft.registry.RegistryKey;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;

import java.util.function.BiConsumer;

import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.between;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.count;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.exactly;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.item;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.key;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.killedByPlayer;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.me;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.pool;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.table;

/** Drops of our creatures, and the truffles a stoutsnout digs up. */
final class CreatureLoot {
    private CreatureLoot() {
    }

    static void entities(LootKit kit, BiConsumer<RegistryKey<LootTable>, LootTable.Builder> out) {
        out.accept(key("entities/barrow_wight"), barrowWight(kit));
        out.accept(key("entities/brown_bear"), brownBear(kit));
        out.accept(key("entities/gaurhoth"), gaurhoth(kit));
        out.accept(key("entities/raven"), raven(kit));
        out.accept(key("entities/thrush"), thrush(kit));
    }

    static void gifts(LootKit kit, BiConsumer<RegistryKey<LootTable>, LootTable.Builder> out) {
        out.accept(key("gameplay/stoutsnout_truffle_dig"), stoutsnoutTruffleDig());
    }

    private static LootTable.Builder barrowWight(LootKit kit) {
        return table()
                .randomSequenceId(Identifier.ofVanilla("entities/creeper"))
                .pool(pool(1)
                        .conditionally(killedByPlayer())
                        .conditionally(kit.lootingChance(0.05F, 0.1F, 0.05F))
                        .with(item(me("old_skull"))))
                .pool(pool(1)
                        .with(item(Items.BONE).apply(count(0, 2)).apply(kit.looting(between(0, 1)))));
    }

    private static LootTable.Builder brownBear(LootKit kit) {
        return table()
                .randomSequenceId(MiddleEarth.id("entities/brown_bear"))
                .pool(pool(1)
                        .with(item(Items.LEATHER).apply(count(0, 2)).apply(kit.looting(between(0, 1)))));
    }

    private static LootTable.Builder gaurhoth(LootKit kit) {
        return table()
                .pool(pool(1)
                        .with(item(me("fang")).apply(count(1, 2)).apply(kit.looting(exactly(1)).withLimit(3))))
                .pool(pool(1)
                        .with(item(me("gaurhoth_pelt")).apply(count(1, 2)).apply(kit.looting(exactly(1)).withLimit(3))))
                .pool(pool(1)
                        .with(item(me("dirty_bone")).apply(count(0, 2))));
    }

    private static LootTable.Builder raven(LootKit kit) {
        return table()
                .randomSequenceId(MiddleEarth.id("entities/raven"))
                .pool(pool(1)
                        .with(item(Items.FEATHER).apply(count(0, 2)).apply(kit.looting(between(0, 1)))));
    }

    private static LootTable.Builder thrush(LootKit kit) {
        return table()
                .randomSequenceId(MiddleEarth.id("entities/thrush"))
                .pool(pool(1)
                        .with(item(Items.FEATHER).apply(count(0, 1)).apply(kit.looting(between(0, 1)))));
    }

    private static LootTable.Builder stoutsnoutTruffleDig() {
        return table()
                .randomSequenceId(MiddleEarth.id("gameplay/stoutsnout_truffle_dig"))
                .pool(pool(1)
                        .with(item(me("truffle"))));
    }
}

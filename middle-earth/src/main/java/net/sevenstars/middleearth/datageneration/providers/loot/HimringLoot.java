package net.sevenstars.middleearth.datageneration.providers.loot;

import net.minecraft.item.Items;
import net.minecraft.loot.LootTable;
import net.minecraft.registry.RegistryKey;

import java.util.function.BiConsumer;

import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.between;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.count;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.damage;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.item;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.key;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.me;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.nothing;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.pool;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.table;

/** The chests and barrels of the fortress of Himring, its halls, undercroft and deeps. */
final class HimringLoot {
    private HimringLoot() {
    }

    static void chests(LootKit kit, BiConsumer<RegistryKey<LootTable>, LootTable.Builder> out) {
        out.accept(key("structures/himring/armoury"), armoury());
        out.accept(key("structures/himring/armoury_barrel"), armouryBarrel());
        out.accept(key("structures/himring/barracks"), barracks());
        out.accept(key("structures/himring/battle"), battle());
        out.accept(key("structures/himring/beacon"), beacon());
        out.accept(key("structures/himring/cellar"), cellar());
        out.accept(key("structures/himring/deep"), deep());
        out.accept(key("structures/himring/garrison"), garrison());
        out.accept(key("structures/himring/garrison_barrel"), garrisonBarrel());
        out.accept(key("structures/himring/granary"), granary());
        out.accept(key("structures/himring/granary_barrel"), granaryBarrel());
        out.accept(key("structures/himring/grave"), grave());
        out.accept(key("structures/himring/kitchen"), kitchen());
        out.accept(key("structures/himring/kitchen_barrel"), kitchenBarrel());
        out.accept(key("structures/himring/smithy"), smithy());
        out.accept(key("structures/himring/stable"), stable());
        out.accept(key("structures/himring/storeroom"), storeroom());
        out.accept(key("structures/himring/stores"), stores());
        out.accept(key("structures/himring/sunken"), sunken());
        out.accept(key("structures/himring/training"), training());
        out.accept(key("structures/himring/training_barrel"), trainingBarrel());
        out.accept(key("structures/himring/undercroft_armoury"), undercroftArmoury());
        out.accept(key("structures/himring/vault"), vault());
    }

    static void generic(LootKit kit, BiConsumer<RegistryKey<LootTable>, LootTable.Builder> out) {
        out.accept(key("structures/himring/hall"), hall());
        out.accept(key("structures/himring/tower"), tower());
    }

    private static LootTable.Builder armoury() {
        return table()
                .pool(pool(between(2, 4))
                        .with(item(Items.ARROW, 5).apply(count(4, 12)))
                        .with(item(me("elven_mail_coif"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("elven_mail_hauberk")).apply(damage(0.1F, 0.45F)))
                        .with(item(me("edhel_steel_spear")).apply(damage(0.1F, 0.45F)))
                        .with(item(Items.IRON_NUGGET, 3).apply(count(2, 6))));
    }

    private static LootTable.Builder armouryBarrel() {
        return table()
                .pool(pool(between(0, 2))
                        .with(nothing(3))
                        .with(item(Items.ARROW, 5).apply(count(2, 8)))
                        .with(item(Items.IRON_NUGGET, 3).apply(count(1, 4)))
                        .with(item(Items.STRING, 2).apply(count(1, 3))));
    }

    private static LootTable.Builder barracks() {
        return table()
                .pool(pool(between(2, 5))
                        .with(item(Items.ARROW, 4).apply(count(3, 10)))
                        .with(item(Items.BONE, 3).apply(count(1, 3)))
                        .with(item(Items.LEATHER, 2))
                        .with(item(Items.STRING, 2).apply(count(1, 3)))
                        .with(item(me("copper_coin"), 6).apply(count(2, 6)))
                        .with(item(me("silver_coin"), 3).apply(count(1, 4))))
                .pool(pool(1)
                        .with(nothing(12))
                        .with(item(me("feanorian_star_brooch"))));
    }

    private static LootTable.Builder battle() {
        return table()
                .pool(pool(between(3, 5))
                        .with(item(Items.ARROW, 4).apply(count(3, 9)))
                        .with(item(Items.BONE, 4).apply(count(2, 4)))
                        .with(item(me("rusted_orcish_mail_coif"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("rusted_orcish_mail_shirt"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("orc_sword"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("orc_axe"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("elven_mail_coif")).apply(damage(0.1F, 0.45F)))
                        .with(item(me("edhel_steel_spear")).apply(damage(0.1F, 0.45F)))
                        .with(item(me("copper_coin"), 2).apply(count(1, 5))));
    }

    private static LootTable.Builder beacon() {
        return table()
                .pool(pool(between(2, 3))
                        .with(item(Items.CHARCOAL, 5).apply(count(3, 8)))
                        .with(item(Items.COAL, 3).apply(count(2, 5)))
                        .with(item(Items.FLINT_AND_STEEL).apply(damage(0.1F, 0.45F)))
                        .with(item(Items.TORCH, 3).apply(count(2, 6))));
    }

    private static LootTable.Builder cellar() {
        return table()
                .pool(pool(between(1, 2))
                        .with(nothing(9))
                        .with(item(Items.GLASS_BOTTLE, 4).apply(count(1, 3)))
                        .with(item(Items.STICK, 3).apply(count(1, 4)))
                        .with(item(Items.HONEY_BOTTLE, 2))
                        .with(item(me("noldorin_pottery_shard")))
                        .with(item(me("feanorean_pottery_shard"))));
    }

    private static LootTable.Builder deep() {
        return table()
                .pool(pool(between(2, 4))
                        .with(item(me("silver_coin"), 5).apply(count(2, 6)))
                        .with(item(me("gold_coin"), 2).apply(count(1, 3)))
                        .with(item(me("noldorin_pottery_shard"), 3))
                        .with(item(me("noldorin_mosaic_tile"), 3))
                        .with(item(Items.NAUTILUS_SHELL))
                        .with(item(me("feanorean_pottery_shard"))))
                .pool(pool(1)
                        .with(nothing(10))
                        .with(item(me("broken_feanorian_helmet")).apply(damage(0.1F, 0.45F)))
                        .with(item(me("broken_feanorian_boots")).apply(damage(0.1F, 0.45F)))
                        .with(item(me("feanorian_star_brooch"), 2)));
    }

    private static LootTable.Builder garrison() {
        return table()
                .pool(pool(between(2, 5))
                        .with(item(Items.ARROW, 4).apply(count(3, 10)))
                        .with(item(Items.BONE, 3).apply(count(1, 3)))
                        .with(item(Items.LEATHER, 2).apply(count(1, 2)))
                        .with(item(Items.STRING, 2).apply(count(1, 3)))
                        .with(item(me("copper_coin"), 6).apply(count(2, 6)))
                        .with(item(me("silver_coin"), 3).apply(count(1, 4))));
    }

    private static LootTable.Builder garrisonBarrel() {
        return table()
                .pool(pool(between(0, 2))
                        .with(nothing(3))
                        .with(item(Items.ARROW, 3).apply(count(2, 6)))
                        .with(item(Items.BONE, 3))
                        .with(item(Items.LEATHER, 2))
                        .with(item(me("copper_coin"), 2).apply(count(1, 3))));
    }

    private static LootTable.Builder granary() {
        return table()
                .pool(pool(between(2, 4))
                        .with(item(Items.WHEAT, 5).apply(count(3, 9)))
                        .with(item(Items.WHEAT_SEEDS, 4).apply(count(3, 8)))
                        .with(item(Items.BEETROOT_SEEDS, 2).apply(count(2, 5)))
                        .with(item(Items.BONE, 2))
                        .with(item(Items.STRING)));
    }

    private static LootTable.Builder granaryBarrel() {
        return table()
                .pool(pool(between(0, 2))
                        .with(nothing(3))
                        .with(item(Items.WHEAT, 4).apply(count(2, 6)))
                        .with(item(Items.WHEAT_SEEDS, 4).apply(count(2, 6)))
                        .with(item(Items.BEETROOT_SEEDS, 2).apply(count(1, 4))));
    }

    private static LootTable.Builder grave() {
        return table()
                .pool(pool(between(2, 4))
                        .with(item(me("silver_coin"), 5).apply(count(2, 6)))
                        .with(item(me("noldorin_pottery_shard"), 3))
                        .with(item(Items.BONE, 3).apply(count(1, 3)))
                        .with(item(me("noldorin_mosaic_tile"), 2))
                        .with(item(me("gold_coin")).apply(count(1, 2)))
                        .with(item(me("feanorean_pottery_shard"))))
                .pool(pool(1)
                        .with(nothing(8))
                        .with(item(me("feanorian_star_brooch"), 2))
                        .with(item(me("noldorin_vase"), 2)));
    }

    private static LootTable.Builder kitchen() {
        return table()
                .pool(pool(between(2, 4))
                        .with(item(Items.BOWL, 3).apply(count(1, 2)))
                        .with(item(Items.BONE, 3).apply(count(1, 3)))
                        .with(item(Items.WHEAT_SEEDS, 3).apply(count(2, 6)))
                        .with(item(me("noldorin_pottery_shard"), 2))
                        .with(item(Items.GLASS_BOTTLE, 2).apply(count(1, 2)))
                        .with(item(me("copper_coin"), 2).apply(count(1, 4)))
                        .with(item(me("feanorean_pottery_shard"))));
    }

    private static LootTable.Builder kitchenBarrel() {
        return table()
                .pool(pool(between(0, 2))
                        .with(nothing(3))
                        .with(item(Items.BOWL, 3))
                        .with(item(Items.WHEAT_SEEDS, 3).apply(count(2, 5)))
                        .with(item(Items.GLASS_BOTTLE, 2).apply(count(1, 2)))
                        .with(item(me("noldorin_pottery_shard")))
                        .with(item(me("feanorean_pottery_shard"))));
    }

    private static LootTable.Builder smithy() {
        return table()
                .pool(pool(between(3, 5))
                        .with(item(Items.IRON_NUGGET, 5).apply(count(3, 9)))
                        .with(item(me("edhel_steel_nugget"), 2).apply(count(1, 4)))
                        .with(item(me("silver_nugget"), 2).apply(count(1, 4)))
                        .with(item(Items.CHARCOAL, 4).apply(count(2, 6)))
                        .with(item(Items.COAL, 3).apply(count(2, 5)))
                        .with(item(Items.FLINT, 2).apply(count(1, 3)))
                        .with(item(Items.IRON_CHAIN).apply(count(1, 3))));
    }

    private static LootTable.Builder stable() {
        return table()
                .pool(pool(between(2, 4))
                        .with(item(Items.WHEAT, 4).apply(count(2, 6)))
                        .with(item(Items.LEATHER, 3).apply(count(1, 3)))
                        .with(item(Items.LEAD, 2))
                        .with(item(Items.STRING, 3).apply(count(1, 4)))
                        .with(item(Items.IRON_NUGGET, 3).apply(count(2, 6)))
                        .with(item(Items.SADDLE))
                        .with(item(Items.IRON_HORSE_ARMOR)));
    }

    private static LootTable.Builder storeroom() {
        return table()
                .pool(pool(between(3, 5))
                        .with(item(Items.GLASS_BOTTLE, 3).apply(count(1, 3)))
                        .with(item(me("noldorin_pottery_shard"), 3))
                        .with(item(Items.CANDLE, 3).apply(count(1, 3)))
                        .with(item(Items.STRING, 2).apply(count(1, 3)))
                        .with(item(me("noldorin_mosaic_tile"), 2))
                        .with(item(me("copper_coin"), 6).apply(count(2, 6)))
                        .with(item(me("silver_coin"), 3).apply(count(1, 4)))
                        .with(item(me("feanorean_pottery_shard"))))
                .pool(pool(1)
                        .with(nothing(4))
                        .with(item(me("noldorin_vase"))));
    }

    private static LootTable.Builder stores() {
        return table()
                .pool(pool(between(1, 3))
                        .with(nothing(5))
                        .with(item(Items.ARROW, 4).apply(count(2, 8)))
                        .with(item(Items.STRING, 3).apply(count(1, 3)))
                        .with(item(Items.LEATHER, 2))
                        .with(item(Items.CANDLE, 3).apply(count(1, 2)))
                        .with(item(Items.IRON_NUGGET, 3).apply(count(1, 4)))
                        .with(item(Items.CHARCOAL, 3).apply(count(1, 4)))
                        .with(item(Items.FLINT, 2).apply(count(1, 3)))
                        .with(item(me("copper_coin"), 2).apply(count(1, 3))));
    }

    private static LootTable.Builder sunken() {
        return table()
                .pool(pool(between(1, 2))
                        .with(nothing(7))
                        .with(item(Items.KELP, 4).apply(count(1, 4)))
                        .with(item(Items.BONE, 3).apply(count(1, 2)))
                        .with(item(me("silver_coin"), 2).apply(count(1, 3)))
                        .with(item(me("noldorin_pottery_shard"), 3))
                        .with(item(Items.NAUTILUS_SHELL))
                        .with(item(me("feanorean_pottery_shard"))));
    }

    private static LootTable.Builder training() {
        return table()
                .pool(pool(between(2, 4))
                        .with(item(Items.ARROW, 5).apply(count(4, 12)))
                        .with(item(Items.BOW, 2).apply(damage(0.1F, 0.45F)))
                        .with(item(Items.STRING, 3).apply(count(1, 4)))
                        .with(item(Items.LEATHER, 2).apply(count(1, 2))));
    }

    private static LootTable.Builder trainingBarrel() {
        return table()
                .pool(pool(between(0, 2))
                        .with(nothing(3))
                        .with(item(Items.ARROW, 5).apply(count(2, 8)))
                        .with(item(Items.STRING, 3).apply(count(1, 3))));
    }

    private static LootTable.Builder undercroftArmoury() {
        return table()
                .pool(pool(between(3, 5))
                        .with(item(Items.ARROW, 4).apply(count(4, 12)))
                        .with(item(me("elven_mail_coif"), 3).apply(damage(0.1F, 0.45F)))
                        .with(item(me("elven_mail_hauberk"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("elven_mail_skirt"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("bronzed_elven_mail_coif"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("bronzed_elven_mail_hauberk")).apply(damage(0.1F, 0.45F)))
                        .with(item(me("edhel_steel_spear"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("edhel_steel_nugget"), 2).apply(count(1, 3))))
                .pool(pool(1)
                        .with(nothing(6))
                        .with(item(me("noldorin_longsword")).apply(damage(0.1F, 0.45F)))
                        .with(item(me("broken_feanorian_sword")))
                        .with(item(me("broken_feanorian_shield"))));
    }

    private static LootTable.Builder vault() {
        return table()
                .pool(pool(1)
                        .with(item(me("noldorin_longsword")).apply(damage(0.85F, 1))))
                .pool(pool(1)
                        .with(item(me("gold_coin")).apply(count(4, 9))))
                .pool(pool(1)
                        .with(item(me("feanorian_star_brooch"))))
                .pool(pool(1)
                        .with(item(me("broken_feanorian_helmet"), 16).apply(damage(0.85F, 1)))
                        .with(item(me("broken_feanorian_lord_helmet"), 4).apply(damage(0.85F, 1)))
                        .with(item(me("broken_feanorian_chestplate"), 16).apply(damage(0.85F, 1)))
                        .with(item(me("broken_feanorian_leggings"), 16).apply(damage(0.85F, 1)))
                        .with(item(me("broken_feanorian_boots"), 16).apply(damage(0.85F, 1)))
                        .with(item(me("broken_feanorian_cloak"), 8).apply(damage(0.85F, 1)))
                        .with(item(me("feanorian_helmet")).apply(damage(0.85F, 1)))
                        .with(item(me("feanorian_chestplate")).apply(damage(0.85F, 1)))
                        .with(item(me("feanorian_leggings")).apply(damage(0.85F, 1)))
                        .with(item(me("feanorian_boots")).apply(damage(0.85F, 1))))
                .pool(pool(between(2, 4))
                        .with(item(me("silver_coin"), 3).apply(count(3, 8)))
                        .with(item(me("noldorin_mosaic_tile"), 2).apply(count(1, 3)))
                        .with(item(me("noldorin_vase"))));
    }

    private static LootTable.Builder hall() {
        return table()
                .pool(pool(between(2, 4))
                        .with(item(me("silver_coin"), 4).apply(count(2, 7)))
                        .with(item(me("gold_coin"), 2).apply(count(1, 3)))
                        .with(item(me("silver_nugget"), 3).apply(count(2, 6)))
                        .with(item(Items.BONE, 3).apply(count(1, 3)))
                        .with(item(Items.ARROW, 2).apply(count(3, 9)))
                        .with(item(Items.BOOK).apply(count(1, 2))))
                .pool(pool(1)
                        .with(item(me("elven_mail_coif")))
                        .with(item(me("elven_mail_hauberk")))
                        .with(item(me("elven_mail_skirt")))
                        .with(item(me("elven_boots")))
                        .with(item(me("elven_silver_gorget_mail_hauberk")))
                        .with(nothing(4)))
                .pool(pool(1)
                        .with(item(me("silver_ingot")))
                        .with(item(me("silver_lantern")))
                        .with(nothing(6)))
                .pool(pool(1)
                        .with(item(me("feanorian_star_brooch")))
                        .with(nothing(5)));
    }

    private static LootTable.Builder tower() {
        return table()
                .pool(pool(between(2, 5))
                        .with(item(Items.ARROW, 4).apply(count(4, 12)))
                        .with(item(Items.BONE, 3).apply(count(1, 4)))
                        .with(item(me("silver_coin"), 3).apply(count(1, 4)))
                        .with(item(Items.IRON_NUGGET, 3).apply(count(2, 6)))
                        .with(item(Items.STRING, 2).apply(count(1, 3))))
                .pool(pool(1)
                        .with(item(me("elven_mail_coif")))
                        .with(item(me("elven_boots")))
                        .with(item(Items.BOW))
                        .with(nothing(5)));
    }
}

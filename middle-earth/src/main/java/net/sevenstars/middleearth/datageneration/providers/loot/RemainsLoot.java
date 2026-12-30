package net.sevenstars.middleearth.datageneration.providers.loot;

import net.minecraft.item.Items;
import net.minecraft.loot.LootTable;
import net.minecraft.registry.RegistryKey;

import java.util.function.BiConsumer;

import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.count;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.damage;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.item;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.key;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.me;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.nothing;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.pool;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.table;

/** What the remains of the fallen hold: the body's chest and head gear, its pouch, and the prop beside it, per site. */
final class RemainsLoot {
    private RemainsLoot() {
    }

    static void remains(LootKit kit, BiConsumer<RegistryKey<LootTable>, LootTable.Builder> out) {
        out.accept(key("remains/desert_wanderer/chest"), desertWandererChest());
        out.accept(key("remains/desert_wanderer/head"), desertWandererHead());
        out.accept(key("remains/desert_wanderer/pouch"), desertWandererPouch());
        out.accept(key("remains/desert_wanderer/prop"), desertWandererProp());
        out.accept(key("remains/dwarf_mine/chest"), dwarfMineChest());
        out.accept(key("remains/dwarf_mine/head"), dwarfMineHead());
        out.accept(key("remains/dwarf_mine/pouch"), dwarfMinePouch());
        out.accept(key("remains/dwarf_mine/prop"), dwarfMineProp());
        out.accept(key("remains/himring_deep/chest"), himringDeepChest());
        out.accept(key("remains/himring_deep/head"), himringDeepHead());
        out.accept(key("remains/himring_deep/pouch"), himringDeepPouch());
        out.accept(key("remains/himring_deep/prop"), himringDeepProp());
        out.accept(key("remains/himring_noldor/chest"), himringNoldorChest());
        out.accept(key("remains/himring_noldor/head"), himringNoldorHead());
        out.accept(key("remains/himring_noldor/pouch"), himringNoldorPouch());
        out.accept(key("remains/himring_noldor/prop"), himringNoldorProp());
        out.accept(key("remains/himring_orc/chest"), himringOrcChest());
        out.accept(key("remains/himring_orc/head"), himringOrcHead());
        out.accept(key("remains/himring_orc/pouch"), himringOrcPouch());
        out.accept(key("remains/himring_orc/prop"), himringOrcProp());
        out.accept(key("remains/khand_war_road/chest"), khandWarRoadChest());
        out.accept(key("remains/khand_war_road/head"), khandWarRoadHead());
        out.accept(key("remains/khand_war_road/pouch"), khandWarRoadPouch());
        out.accept(key("remains/khand_war_road/prop"), khandWarRoadProp());
        out.accept(key("remains/moria/chest"), moriaChest());
        out.accept(key("remains/moria/head"), moriaHead());
        out.accept(key("remains/moria/pouch"), moriaPouch());
        out.accept(key("remains/moria/prop"), moriaProp());
        out.accept(key("remains/old_battlefield/chest"), oldBattlefieldChest());
        out.accept(key("remains/old_battlefield/head"), oldBattlefieldHead());
        out.accept(key("remains/old_battlefield/pouch"), oldBattlefieldPouch());
        out.accept(key("remains/old_battlefield/prop"), oldBattlefieldProp());
        out.accept(key("remains/orc_camp/chest"), orcCampChest());
        out.accept(key("remains/orc_camp/head"), orcCampHead());
        out.accept(key("remains/orc_camp/pouch"), orcCampPouch());
        out.accept(key("remains/orc_camp/prop"), orcCampProp());
    }

    private static LootTable.Builder desertWandererChest() {
        return table()
                .pool(pool(1)
                        .with(nothing(8))
                        .with(item(me("leather_vest"), 5).apply(damage(0.1F, 0.45F)))
                        .with(item(me("gambeson"), 4).apply(damage(0.1F, 0.45F)))
                        .with(item(me("leather_scale_vest"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("arming_coat"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("gondorian_leather_cuirass")).apply(damage(0.1F, 0.45F)))
                        .with(item(me("mordor_black_numenorean_plate_chestplate")).apply(damage(0.1F, 0.45F))));
    }

    private static LootTable.Builder desertWandererHead() {
        return table()
                .pool(pool(1)
                        .with(nothing(12))
                        .with(item(me("kettle_hat"), 4).apply(damage(0.1F, 0.45F)))
                        .with(item(me("kettle_hat_with_coif"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("wanderer_hat"), 3).apply(damage(0.1F, 0.45F)))
                        .with(item(me("straw_hat"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("gambeson_cap"), 3).apply(damage(0.1F, 0.45F)))
                        .with(item(me("gondorian_cabasset_helmet")).apply(damage(0.1F, 0.45F)))
                        .with(item(me("mordor_black_numenorean_plate_helmet")).apply(damage(0.1F, 0.45F))));
    }

    private static LootTable.Builder desertWandererPouch() {
        return table()
                .pool(pool(1)
                        .with(nothing(10))
                        .with(item(me("copper_coin"), 4).apply(count(1, 5)))
                        .with(item(me("silver_coin"), 2).apply(count(1, 3)))
                        .with(item(me("gold_coin")).apply(count(1, 1))));
    }

    private static LootTable.Builder desertWandererProp() {
        return table()
                .pool(pool(1)
                        .with(nothing(12))
                        .with(item(me("steel_spear"), 4).apply(damage(0.05F, 0.35F)))
                        .with(item(me("bronze_spear"), 3).apply(damage(0.05F, 0.35F)))
                        .with(item(me("iron_dagger"), 4).apply(damage(0.05F, 0.35F)))
                        .with(item(me("bronze_dagger"), 3).apply(damage(0.05F, 0.35F)))
                        .with(item(me("steel_sword")).apply(damage(0.05F, 0.35F)))
                        .with(item(me("round_shield"), 2).apply(damage(0.05F, 0.35F)))
                        .with(item(me("gondorian_dagger")).apply(damage(0.05F, 0.35F)))
                        .with(item(me("black_numenorean_dagger")).apply(damage(0.05F, 0.35F)))
                        .with(item(me("black_numenorean_spear")).apply(damage(0.05F, 0.35F))));
    }

    private static LootTable.Builder dwarfMineChest() {
        return table()
                .pool(pool(1)
                        .with(nothing(8))
                        .with(item(me("dwarven_miner_gambeson"), 6).apply(damage(0.1F, 0.45F)))
                        .with(item(me("dwarven_gambeson"), 4).apply(damage(0.1F, 0.45F)))
                        .with(item(me("longbeard_leather_hauberk"), 3).apply(damage(0.1F, 0.45F)))
                        .with(item(me("dwarven_mail_hauberk"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("moria_ruined_dwarven_hauberk"), 2).apply(damage(0.1F, 0.45F))));
    }

    private static LootTable.Builder dwarfMineHead() {
        return table()
                .pool(pool(1)
                        .with(nothing(10))
                        .with(item(me("dwarven_miner_helmet"), 6).apply(damage(0.1F, 0.45F)))
                        .with(item(me("dwarven_mail_coif"), 3).apply(damage(0.1F, 0.45F)))
                        .with(item(me("erebor_leather_helmet"), 3).apply(damage(0.1F, 0.45F)))
                        .with(item(me("longbeard_segmented_helmet"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("moria_ruined_dwarven_helmet"), 2).apply(damage(0.1F, 0.45F))));
    }

    private static LootTable.Builder dwarfMinePouch() {
        return table()
                .pool(pool(1)
                        .with(nothing(8))
                        .with(item(me("copper_coin"), 3).apply(count(1, 4)))
                        .with(item(me("silver_coin")).apply(count(1, 2))));
    }

    private static LootTable.Builder dwarfMineProp() {
        return table()
                .pool(pool(1)
                        .with(nothing(14))
                        .with(item(me("steel_pickaxe"), 5).apply(damage(0.05F, 0.35F)))
                        .with(item(me("khazad_steel_pickaxe"), 3).apply(damage(0.05F, 0.35F)))
                        .with(item(me("bronze_pickaxe"), 3).apply(damage(0.05F, 0.35F)))
                        .with(item(me("steel_shovel"), 3).apply(damage(0.05F, 0.35F)))
                        .with(item(me("khazad_steel_axe"), 2).apply(damage(0.05F, 0.35F)))
                        .with(item(me("erebor_axe"), 2).apply(damage(0.05F, 0.35F)))
                        .with(item(me("ruined_dwarven_shield"), 2).apply(damage(0.05F, 0.35F)))
                        .with(item(me("erebor_dagger")).apply(damage(0.05F, 0.35F))));
    }

    private static LootTable.Builder himringDeepChest() {
        return table()
                .pool(pool(1)
                        .with(nothing(5))
                        .with(item(me("broken_feanorian_chestplate"), 4).apply(damage(0.1F, 0.45F))));
    }

    private static LootTable.Builder himringDeepHead() {
        return table()
                .pool(pool(1)
                        .with(nothing(5))
                        .with(item(me("broken_feanorian_helmet"), 4).apply(damage(0.1F, 0.45F))));
    }

    private static LootTable.Builder himringDeepPouch() {
        return table()
                .pool(pool(1)
                        .with(nothing(8))
                        .with(item(me("silver_coin"), 3).apply(count(1, 2)))
                        .with(item(me("feanorian_star_brooch"))));
    }

    private static LootTable.Builder himringDeepProp() {
        return table()
                .pool(pool(1)
                        .with(nothing(6))
                        .with(item(me("broken_feanorian_sword"), 3))
                        .with(item(me("broken_feanorian_spear"), 3))
                        .with(item(me("broken_feanorian_shield"), 2))
                        .with(item(me("edhel_steel_spear")).apply(damage(0.1F, 0.45F))));
    }

    private static LootTable.Builder himringNoldorChest() {
        return table()
                .pool(pool(1)
                        .with(nothing(5))
                        .with(item(me("elven_mail_hauberk"), 3).apply(damage(0.1F, 0.45F)))
                        .with(item(me("bronzed_elven_mail_hauberk"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("elven_silver_gorget_mail_hauberk")).apply(damage(0.1F, 0.45F)))
                        .with(item(me("bronzed_elven_padded_mail_hauberk")).apply(damage(0.1F, 0.45F))));
    }

    private static LootTable.Builder himringNoldorHead() {
        return table()
                .pool(pool(1)
                        .with(nothing(6))
                        .with(item(me("elven_mail_coif"), 4).apply(damage(0.1F, 0.45F)))
                        .with(item(me("bronzed_elven_mail_coif"), 3).apply(damage(0.1F, 0.45F))));
    }

    private static LootTable.Builder himringNoldorPouch() {
        return table()
                .pool(pool(1)
                        .with(nothing(8))
                        .with(item(me("silver_coin"), 3).apply(count(1, 2)))
                        .with(item(me("feanorian_star_brooch"))));
    }

    private static LootTable.Builder himringNoldorProp() {
        return table()
                .pool(pool(1)
                        .with(nothing(6))
                        .with(item(me("noldorin_longsword")).apply(damage(0.1F, 0.45F)))
                        .with(item(me("edhel_steel_spear"), 3).apply(damage(0.1F, 0.45F)))
                        .with(item(me("edhel_steel_sword"), 2).apply(damage(0.1F, 0.45F))));
    }

    private static LootTable.Builder himringOrcChest() {
        return table()
                .pool(pool(1)
                        .with(nothing(6))
                        .with(item(me("rusted_orcish_mail_shirt"), 3).apply(damage(0.1F, 0.45F)))
                        .with(item(me("rusted_orcish_mail_hauberk"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("rusted_orcish_mail_coat"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("orcish_scale_vest")).apply(damage(0.1F, 0.45F))));
    }

    private static LootTable.Builder himringOrcHead() {
        return table()
                .pool(pool(1)
                        .with(nothing(6))
                        .with(item(me("orcish_helmet"), 3).apply(damage(0.1F, 0.45F)))
                        .with(item(me("orcish_sallet"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("rusted_orcish_mail_coif"), 3).apply(damage(0.1F, 0.45F)))
                        .with(item(me("orcish_braced_helmet")).apply(damage(0.1F, 0.45F))));
    }

    private static LootTable.Builder himringOrcPouch() {
        return table()
                .pool(pool(1)
                        .with(nothing(10))
                        .with(item(me("copper_coin"), 3).apply(count(1, 3)))
                        .with(item(Items.BONE, 2)));
    }

    private static LootTable.Builder himringOrcProp() {
        return table()
                .pool(pool(1)
                        .with(nothing(6))
                        .with(item(me("orc_sword"), 3).apply(damage(0.1F, 0.45F)))
                        .with(item(me("orc_axe"), 3).apply(damage(0.1F, 0.45F)))
                        .with(item(me("orc_spear"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("orc_knife"), 2).apply(damage(0.1F, 0.45F))));
    }

    private static LootTable.Builder khandWarRoadChest() {
        return table()
                .pool(pool(1)
                        .with(nothing(8))
                        .with(item(me("leather_vest"), 5).apply(damage(0.05F, 0.35F)))
                        .with(item(me("gambeson"), 5).apply(damage(0.05F, 0.35F)))
                        .with(item(me("leather_scale_vest"), 3).apply(damage(0.05F, 0.35F)))
                        .with(item(me("rusted_mordor_cuirass"), 3).apply(damage(0.05F, 0.35F)))
                        .with(item(me("mail_hauberk"), 2).apply(damage(0.05F, 0.35F)))
                        .with(item(me("gondorian_mail_hauberk")).apply(damage(0.05F, 0.35F))));
    }

    private static LootTable.Builder khandWarRoadHead() {
        return table()
                .pool(pool(1)
                        .with(nothing(10))
                        .with(item(me("rusted_mordor_helmet"), 3).apply(damage(0.05F, 0.35F)))
                        .with(item(me("rusted_mordor_kettle_hat"), 3).apply(damage(0.05F, 0.35F)))
                        .with(item(me("kettle_hat"), 4).apply(damage(0.05F, 0.35F)))
                        .with(item(me("kettle_hat_with_coif"), 2).apply(damage(0.05F, 0.35F)))
                        .with(item(me("gambeson_cap"), 4).apply(damage(0.05F, 0.35F)))
                        .with(item(me("mail_coif"), 2).apply(damage(0.05F, 0.35F)))
                        .with(item(me("wanderer_hat"), 2).apply(damage(0.05F, 0.35F)))
                        .with(item(me("gondorian_soldier_helmet")).apply(damage(0.05F, 0.35F))));
    }

    private static LootTable.Builder khandWarRoadPouch() {
        return table()
                .pool(pool(1)
                        .with(nothing(10))
                        .with(item(me("copper_coin"), 3).apply(count(1, 3)))
                        .with(item(me("silver_coin")).apply(count(1, 2))));
    }

    private static LootTable.Builder khandWarRoadProp() {
        return table()
                .pool(pool(1)
                        .with(nothing(8))
                        .with(item(me("bronze_sword"), 3).apply(damage(0.05F, 0.35F)))
                        .with(item(me("bronze_spear"), 4).apply(damage(0.05F, 0.35F)))
                        .with(item(me("bronze_axe"), 3).apply(damage(0.05F, 0.35F)))
                        .with(item(me("mordor_scimitar"), 3).apply(damage(0.05F, 0.35F)))
                        .with(item(me("mordor_spear"), 3).apply(damage(0.05F, 0.35F)))
                        .with(item(me("round_shield"), 4).apply(damage(0.05F, 0.35F)))
                        .with(item(me("mordor_round_shield"), 2).apply(damage(0.05F, 0.35F)))
                        .with(item(me("orcish_bow"), 2).apply(damage(0.05F, 0.35F)))
                        .with(item(me("mordor_bow"), 2).apply(damage(0.05F, 0.35F)))
                        .with(item(me("iron_dagger"), 2).apply(damage(0.05F, 0.35F)))
                        .with(item(me("gondorian_spear")).apply(damage(0.05F, 0.35F))));
    }

    private static LootTable.Builder moriaChest() {
        return table()
                .pool(pool(1)
                        .with(nothing(8))
                        .with(item(me("moria_goblin_cloth_coat"), 3).apply(damage(0.1F, 0.45F)))
                        .with(item(me("moria_goblin_snaga_cuirass"), 3).apply(damage(0.1F, 0.45F)))
                        .with(item(me("moria_goblin_hauberk"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("moria_ruined_dwarven_hauberk"), 4).apply(damage(0.1F, 0.45F))));
    }

    private static LootTable.Builder moriaHead() {
        return table()
                .pool(pool(1)
                        .with(nothing(10))
                        .with(item(me("moria_goblin_snaga_helmet"), 4).apply(damage(0.1F, 0.45F)))
                        .with(item(me("moria_goblin_snaga_nasal_helmet"), 3).apply(damage(0.1F, 0.45F)))
                        .with(item(me("moria_ruined_dwarven_helmet"), 4).apply(damage(0.1F, 0.45F)))
                        .with(item(me("rusted_orcish_mail_coif"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("dwarven_mail_coif"), 2).apply(damage(0.1F, 0.45F))));
    }

    private static LootTable.Builder moriaPouch() {
        return table()
                .pool(pool(1)
                        .with(nothing(13))
                        .with(item(me("copper_coin"), 4).apply(count(1, 3)))
                        .with(item(me("silver_coin"), 2).apply(count(1, 2)))
                        .with(item(me("gold_coin")).apply(count(1, 1))));
    }

    private static LootTable.Builder moriaProp() {
        return table()
                .pool(pool(1)
                        .with(nothing(14))
                        .with(item(me("moria_goblin_spear"), 3).apply(damage(0.05F, 0.35F)))
                        .with(item(me("moria_goblin_falchion"), 3).apply(damage(0.05F, 0.35F)))
                        .with(item(me("moria_goblin_bow")).apply(damage(0.05F, 0.35F)))
                        .with(item(me("moria_goblins_buckler_shield"), 2).apply(damage(0.05F, 0.35F)))
                        .with(item(me("ruined_dwarven_shield"), 2).apply(damage(0.05F, 0.35F)))
                        .with(item(me("ruined_dwarven_cross_shield")).apply(damage(0.05F, 0.35F)))
                        .with(item(me("khazad_steel_axe"), 2).apply(damage(0.05F, 0.35F)))
                        .with(item(me("khazad_steel_pickaxe"), 2).apply(damage(0.05F, 0.35F))));
    }

    private static LootTable.Builder oldBattlefieldChest() {
        return table()
                .pool(pool(1)
                        .with(nothing(6))
                        .with(item(me("mail_hauberk"), 3).apply(damage(0.1F, 0.45F)))
                        .with(item(me("gambeson"), 3).apply(damage(0.1F, 0.45F)))
                        .with(item(me("gondorian_mail_hauberk"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("rohirric_scale_hauberk")).apply(damage(0.1F, 0.45F)))
                        .with(item(me("rusted_mordor_cuirass"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("rusted_orcish_mail_hauberk"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("leather_vest"), 2).apply(damage(0.1F, 0.45F))));
    }

    private static LootTable.Builder oldBattlefieldHead() {
        return table()
                .pool(pool(1)
                        .with(nothing(8))
                        .with(item(me("kettle_hat"), 3).apply(damage(0.1F, 0.45F)))
                        .with(item(me("mail_coif"), 3).apply(damage(0.1F, 0.45F)))
                        .with(item(me("gondorian_soldier_helmet"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("rohirric_militia_helmet"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("rusted_mordor_helmet"), 3).apply(damage(0.1F, 0.45F)))
                        .with(item(me("rusted_mordor_kettle_hat"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("orcish_helmet"), 2).apply(damage(0.1F, 0.45F))));
    }

    private static LootTable.Builder oldBattlefieldPouch() {
        return table()
                .pool(pool(1)
                        .with(nothing(10))
                        .with(item(me("copper_coin"), 3).apply(count(1, 3)))
                        .with(item(me("silver_coin")).apply(count(1, 2))));
    }

    private static LootTable.Builder oldBattlefieldProp() {
        return table()
                .pool(pool(1)
                        .with(nothing(8))
                        .with(item(me("steel_sword"), 3).apply(damage(0.05F, 0.35F)))
                        .with(item(me("steel_spear"), 3).apply(damage(0.05F, 0.35F)))
                        .with(item(me("gondorian_sword"), 2).apply(damage(0.05F, 0.35F)))
                        .with(item(me("gondorian_spear"), 2).apply(damage(0.05F, 0.35F)))
                        .with(item(me("gondorian_shield"), 2).apply(damage(0.05F, 0.35F)))
                        .with(item(me("rohirric_shield"), 2).apply(damage(0.05F, 0.35F)))
                        .with(item(me("kite_shield"), 2).apply(damage(0.05F, 0.35F)))
                        .with(item(me("round_shield"), 2).apply(damage(0.05F, 0.35F)))
                        .with(item(me("mordor_spear"), 2).apply(damage(0.05F, 0.35F)))
                        .with(item(me("mordor_scimitar"), 2).apply(damage(0.05F, 0.35F)))
                        .with(item(me("mordor_round_shield")).apply(damage(0.05F, 0.35F)))
                        .with(item(me("orc_axe"), 2).apply(damage(0.05F, 0.35F)))
                        .with(item(me("iron_dagger"), 2).apply(damage(0.05F, 0.35F))));
    }

    private static LootTable.Builder orcCampChest() {
        return table()
                .pool(pool(1)
                        .with(nothing(8))
                        .with(item(me("orcish_leather_chestplate"), 5).apply(damage(0.1F, 0.45F)))
                        .with(item(me("orcish_scale_vest"), 3).apply(damage(0.1F, 0.45F)))
                        .with(item(me("rusted_orcish_mail_coat"), 3).apply(damage(0.1F, 0.45F)))
                        .with(item(me("orcish_mail_coat"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("rusted_orcish_mail_hauberk"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("orcish_brown_fur_surcoat_with_bone"), 2).apply(damage(0.1F, 0.45F))));
    }

    private static LootTable.Builder orcCampHead() {
        return table()
                .pool(pool(1)
                        .with(nothing(10))
                        .with(item(me("orcish_helmet"), 5).apply(damage(0.1F, 0.45F)))
                        .with(item(me("orcish_mail_coif"), 3).apply(damage(0.1F, 0.45F)))
                        .with(item(me("rusted_orcish_mail_coif"), 3).apply(damage(0.1F, 0.45F)))
                        .with(item(me("goblin_town_cap"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("mordor_nasal_helmet"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("rusted_mordor_helmet"), 2).apply(damage(0.1F, 0.45F)))
                        .with(item(me("uruk_hai_light_helmet")).apply(damage(0.1F, 0.45F))));
    }

    private static LootTable.Builder orcCampPouch() {
        return table()
                .pool(pool(1)
                        .with(nothing(10))
                        .with(item(me("copper_coin"), 2).apply(count(1, 3))));
    }

    private static LootTable.Builder orcCampProp() {
        return table()
                .pool(pool(1)
                        .with(nothing(14))
                        .with(item(me("orc_sword"), 3).apply(damage(0.05F, 0.35F)))
                        .with(item(me("orc_axe"), 3).apply(damage(0.05F, 0.35F)))
                        .with(item(me("orc_spear"), 3).apply(damage(0.05F, 0.35F)))
                        .with(item(me("orc_knife"), 3).apply(damage(0.05F, 0.35F)))
                        .with(item(me("crude_falchion"), 2).apply(damage(0.05F, 0.35F)))
                        .with(item(me("crude_dagger"), 2).apply(damage(0.05F, 0.35F)))
                        .with(item(me("mordor_wooden_shield"), 2).apply(damage(0.05F, 0.35F)))
                        .with(item(me("gundabad_wooden_shield"), 2).apply(damage(0.05F, 0.35F)))
                        .with(item(me("orcish_bow")).apply(damage(0.05F, 0.35F)))
                        .with(item(me("crude_pickaxe")).apply(damage(0.05F, 0.35F))));
    }
}

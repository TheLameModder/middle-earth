package net.sevenstars.middleearth.datageneration.providers.loot;

import net.minecraft.item.Items;
import net.minecraft.loot.LootTable;
import net.minecraft.registry.RegistryKey;

import java.util.function.BiConsumer;

import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.between;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.chance;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.count;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.damage;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.item;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.key;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.me;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.nothing;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.pool;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.table;

/** The chests of the Longbeard halls, the deep camps, the Misty mines, Eregion, Tol Fuin and the Mordor ruins. */
final class StructureLoot {
    private StructureLoot() {
    }

    static void chests(LootKit kit, BiConsumer<RegistryKey<LootTable>, LootTable.Builder> out) {
        out.accept(key("structures/deep_camp/dwarf_hoard"), deepCampDwarfHoard());
        out.accept(key("structures/deep_camp/orc_hoard"), deepCampOrcHoard());
        out.accept(key("structures/longbeards/brewery"), longbeardsBrewery());
        out.accept(key("structures/longbeards/firewood"), longbeardsFirewood());
        out.accept(key("structures/longbeards/herbs"), longbeardsHerbs());
        out.accept(key("structures/longbeards/household"), longbeardsHousehold());
        out.accept(key("structures/longbeards/mining"), longbeardsMining());
        out.accept(key("structures/longbeards/provisions"), longbeardsProvisions());
        out.accept(key("structures/misty/dwarf_mine"), mistyDwarfMine());
        out.accept(key("structures/ruins/mordor"), ruinsMordor());
    }

    static void generic(LootKit kit, BiConsumer<RegistryKey<LootTable>, LootTable.Builder> out) {
        out.accept(key("structures/eregion/hall"), eregionHall());
        out.accept(key("structures/tol_fuin/camp"), tolFuinCamp());
        out.accept(key("structures/tol_fuin/watch_tower"), tolFuinWatchTower());
    }

    private static LootTable.Builder deepCampDwarfHoard() {
        return table()
                .pool(pool(between(4, 8))
                        .with(item(Items.IRON_INGOT, 10).apply(count(1, 4)))
                        .with(item(me("silver_ingot"), 6).apply(count(1, 3)))
                        .with(item(Items.GOLD_INGOT, 4).apply(count(1, 3)))
                        .with(item(me("lead_ingot"), 5).apply(count(1, 3)))
                        .with(item(me("silver_coin"), 12).apply(count(2, 9)))
                        .with(item(me("gold_coin"), 6).apply(count(1, 4)))
                        .with(item(me("silver_coin_pile"), 2).apply(count(1, 1)))
                        .with(item(me("raw_ruby"), 2).apply(count(1, 1)))
                        .with(item(me("raw_beryl"), 2).apply(count(1, 1)))
                        .with(item(me("raw_opal"), 2).apply(count(1, 1)))
                        .with(item(me("raw_sapphire")).apply(count(1, 1)))
                        .with(item(me("mithril_nugget")).apply(count(1, 2))));
    }

    private static LootTable.Builder deepCampOrcHoard() {
        return table()
                .pool(pool(between(4, 7))
                        .with(item(me("crude_ingot"), 10).apply(count(1, 4)))
                        .with(item(me("crude_nugget"), 10).apply(count(2, 7)))
                        .with(item(Items.IRON_INGOT, 6).apply(count(1, 3)))
                        .with(item(me("silver_nugget"), 6).apply(count(1, 5)))
                        .with(item(me("copper_coin"), 12).apply(count(3, 12)))
                        .with(item(me("silver_coin"), 6).apply(count(1, 5)))
                        .with(item(me("gold_coin"), 2).apply(count(1, 2)))
                        .with(item(me("raw_ruby")).apply(count(1, 1)))
                        .with(item(me("raw_onyx"), 2).apply(count(1, 1)))
                        .with(item(me("raw_opal")).apply(count(1, 1)))
                        .with(item(me("dirty_bone"), 6).apply(count(1, 3))));
    }

    private static LootTable.Builder longbeardsBrewery() {
        return table()
                .pool(pool(between(2, 4))
                        .with(item(Items.WHEAT, 4).apply(count(2, 8)))
                        .with(item(Items.SUGAR, 2).apply(count(1, 4)))
                        .with(item(Items.APPLE, 2).apply(count(1, 3)))
                        .with(item(Items.SWEET_BERRIES, 2).apply(count(1, 4))))
                .pool(pool(between(1, 2))
                        .with(item(Items.HONEYCOMB, 2).apply(count(1, 2)))
                        .with(item(Items.HONEY_BOTTLE, 2))
                        .with(item(Items.GLASS_BOTTLE, 3).apply(count(1, 4)))
                        .with(nothing(1)));
    }

    private static LootTable.Builder longbeardsFirewood() {
        return table()
                .pool(pool(between(2, 4))
                        .with(item(Items.SPRUCE_LOG, 3).apply(count(1, 4)))
                        .with(item(me("larch_log"), 2).apply(count(1, 4)))
                        .with(item(Items.STICK, 2).apply(count(2, 6))));
    }

    private static LootTable.Builder longbeardsHerbs() {
        return table()
                .pool(pool(between(1, 3))
                        .with(item(me("pipeweed"), 3).apply(count(1, 3)))
                        .with(item(me("dried_pipeweed"), 2).apply(count(1, 2)))
                        .with(item(me("garlic"), 2).apply(count(1, 2)))
                        .with(item(Items.BROWN_MUSHROOM, 2).apply(count(1, 3)))
                        .with(item(Items.RED_MUSHROOM).apply(count(1, 2)))
                        .with(item(Items.BOWL).apply(count(1, 2))))
                .pool(pool(between(0, 1))
                        .with(item(me("vegetable_soup"), 3))
                        .with(item(me("athelas")))
                        .with(nothing(4)));
    }

    private static LootTable.Builder longbeardsHousehold() {
        return table()
                .pool(pool(between(1, 3))
                        .with(item(Items.CANDLE, 3).apply(count(1, 2)))
                        .with(item(Items.WHITE_WOOL, 2).apply(count(1, 3)))
                        .with(item(Items.STRING, 2).apply(count(1, 4)))
                        .with(item(Items.LEATHER, 2).apply(count(1, 2)))
                        .with(item(Items.BOWL, 2).apply(count(1, 2)))
                        .with(item(Items.BOOK)))
                .pool(pool(between(0, 1))
                        .with(item(me("dwarven_gambeson"), 2))
                        .with(item(me("erebor_cape")))
                        .with(item(me("dwarven_boots"), 2))
                        .with(item(me("broadhoof_goat_leather_armor")))
                        .with(item(me("dwarven_miner_helmet")))
                        .with(item(me("erebor_leather_helmet")))
                        .with(item(me("dwarven_miner_gambeson")).apply(damage(0.5F, 0.9F)))
                        .with(nothing(4)))
                .pool(pool(between(0, 1))
                        .with(item(me("copper_coin")).apply(count(1, 5)))
                        .with(nothing(1)));
    }

    private static LootTable.Builder longbeardsMining() {
        return table()
                .pool(pool(between(1, 3))
                        .with(item(Items.COAL, 4).apply(count(1, 6)))
                        .with(item(Items.TORCH, 3).apply(count(2, 6)))
                        .with(item(me("rope"), 2).apply(count(1, 4))))
                .pool(pool(between(1, 2))
                        .with(item(me("raw_tin"), 3).apply(count(1, 3)))
                        .with(item(me("raw_lead"), 2).apply(count(1, 3)))
                        .with(item(me("raw_zinc"), 2).apply(count(1, 2)))
                        .with(item(Items.RAW_IRON, 2).apply(count(1, 3)))
                        .with(item(Items.RAW_COPPER, 3).apply(count(1, 4)))
                        .with(item(me("raw_silver")))
                        .with(nothing(1)))
                .pool(pool(between(0, 1))
                        .with(item(me("bronze_pickaxe"), 4))
                        .with(item(me("dwarven_miner_helmet"), 2))
                        .with(item(me("steel_pickaxe")))
                        .with(nothing(6)));
    }

    private static LootTable.Builder longbeardsProvisions() {
        return table()
                .pool(pool(between(2, 4))
                        .with(item(Items.WHEAT, 3).apply(count(2, 6)))
                        .with(item(Items.BREAD, 3).apply(count(1, 3)))
                        .with(item(Items.POTATO, 2).apply(count(1, 4)))
                        .with(item(Items.CARROT, 2).apply(count(1, 4)))
                        .with(item(Items.BEETROOT).apply(count(1, 3)))
                        .with(item(Items.APPLE, 2).apply(count(1, 3)))
                        .with(item(Items.EGG).apply(count(1, 3))))
                .pool(pool(between(1, 2))
                        .with(item(me("onion"), 2).apply(count(1, 3)))
                        .with(item(me("leek"), 2).apply(count(1, 3)))
                        .with(item(me("garlic"), 2).apply(count(1, 2)))
                        .with(item(Items.HONEY_BOTTLE))
                        .with(item(Items.SUGAR).apply(count(1, 3))))
                .pool(pool(between(0, 1))
                        .with(item(me("cram"), 2).apply(count(1, 2)))
                        .with(item(Items.COOKED_MUTTON, 2).apply(count(1, 2)))
                        .with(item(Items.COOKED_CHICKEN).apply(count(1, 2)))
                        .with(item(me("cooked_meat_skewer")))
                        .with(nothing(2)));
    }

    private static LootTable.Builder mistyDwarfMine() {
        return table()
                .pool(pool(between(2, 4))
                        .with(item(Items.COAL, 10).apply(count(2, 6)))
                        .with(item(Items.RAW_IRON, 6).apply(count(1, 3)))
                        .with(item(Items.RAW_COPPER, 6).apply(count(1, 4)))
                        .with(item(me("raw_tin"), 6).apply(count(1, 3)))
                        .with(item(me("raw_lead"), 4).apply(count(1, 2)))
                        .with(item(Items.IRON_NUGGET, 6).apply(count(2, 6)))
                        .with(item(me("tin_nugget"), 4).apply(count(2, 5)))
                        .with(item(Items.FLINT, 4).apply(count(1, 3)))
                        .with(item(me("rope"), 6).apply(count(1, 4)))
                        .with(item(Items.CANDLE, 4).apply(count(1, 3)))
                        .with(item(me("cram"), 3).apply(count(1, 2)))
                        .with(item(me("pickaxe_head"), 2))
                        .with(item(me("shovel_head"), 2))
                        .with(item(me("iron_chisel"), 2).apply(damage(0.3F, 0.8F)))
                        .with(item(Items.IRON_PICKAXE).apply(damage(0.6F, 0.95F))))
                .pool(pool(between(0, 1))
                        .with(item(me("raw_silver"), 4).apply(count(1, 2)))
                        .with(item(me("silver_nugget"), 4).apply(count(1, 4)))
                        .with(item(me("dwarven_miner_helmet")).apply(damage(0.5F, 0.9F)))
                        .with(item(me("mithril_nugget")).apply(count(1, 1)))
                        .with(nothing(14)));
    }

    private static LootTable.Builder ruinsMordor() {
        return table()
                .pool(pool(between(1, 3))
                        .with(item(me("ash"))))
                .pool(pool(between(0, 1))
                        .with(item(me("embers"))))
                .pool(pool(between(0, 2))
                        .with(item(me("scorched_grass"))))
                .pool(pool(between(0, 2))
                        .with(item(me("dirty_bone"))))
                .pool(pool(between(0, 1))
                        .with(item(me("crude_ingot"))))
                .pool(pool(between(0, 3))
                        .with(item(me("crude_nugget"))))
                .pool(pool(between(0, 2))
                        .with(item(me("copper_coin"))))
                .pool(pool(1)
                        .with(item(me("mordor_banner_pattern"), 2))
                        .with(item(me("mordor_dagger")))
                        .with(item(me("orc_knife")))
                        .with(item(me("crude_spear")))
                        .with(nothing(5)))
                .pool(pool(1)
                        .with(item(me("silver_coin"), 10).apply(count(1, 2)))
                        .with(item(me("silver_nugget"), 8).apply(count(1, 3)))
                        .with(item(me("gold_coin"), 2))
                        .with(item(me("raw_beryl"), 4))
                        .with(item(me("raw_opal"), 4))
                        .with(item(me("raw_onyx"), 8))
                        .with(item(me("raw_moonstone"), 4))
                        .with(item(me("raw_ruby"), 2))
                        .with(item(me("raw_sapphire"), 2))
                        .with(item(me("raw_hadorite"), 2))
                        .with(item(me("raw_adamant")))
                        .with(nothing(188)))
                .pool(pool(1)
                        .with(item(me("rusted_mordor_helmet"), 2))
                        .with(item(me("rusted_mordor_cuirass"), 2))
                        .with(item(me("rusted_mordor_plate_boots"), 2))
                        .with(item(me("mordor_dagger"), 2))
                        .with(item(me("mordor_falchion"), 2))
                        .with(nothing(23)))
                .pool(pool(1)
                        .conditionally(chance(0.01F))
                        .with(item(me("masterwork_lapidary_scroll"))))
                .pool(pool(1)
                        .conditionally(chance(0.002F))
                        .with(item(me("relic_lapidary_scroll"))));
    }

    private static LootTable.Builder eregionHall() {
        return table()
                .pool(pool(between(2, 4))
                        .with(item(me("silver_coin"), 4).apply(count(2, 6)))
                        .with(item(me("silver_nugget"), 3).apply(count(1, 4)))
                        .with(item(me("gold_coin"), 2).apply(count(1, 2)))
                        .with(item(Items.BOOK))
                        .with(item(me("noldorin_pottery_shard"), 3).apply(count(1, 3)))
                        .with(item(me("eregion_pottery_shard"))))
                .pool(pool(1)
                        .with(item(me("broken_eregion_helmet")))
                        .with(item(me("broken_eregion_chestplate")))
                        .with(item(me("broken_eregion_leggings")))
                        .with(item(me("broken_eregion_boots")))
                        .with(item(me("broken_eregion_cloak")))
                        .with(item(me("broken_eregion_sword")))
                        .with(item(me("broken_eregion_spear")))
                        .with(item(me("broken_eregion_shield")))
                        .with(nothing(16)))
                .pool(pool(1)
                        .with(item(me("eregion_helmet")))
                        .with(item(me("eregion_chestplate")))
                        .with(item(me("eregion_leggings")))
                        .with(item(me("eregion_boots")))
                        .with(item(me("eregion_cloak")))
                        .with(nothing(95)))
                .pool(pool(1)
                        .with(item(me("eregion_seal")))
                        .with(nothing(4)));
    }

    private static LootTable.Builder tolFuinCamp() {
        return table()
                .pool(pool(between(2, 5))
                        .with(item(Items.ARROW, 4).apply(count(2, 8)))
                        .with(item(Items.BONE, 4).apply(count(1, 4)))
                        .with(item(Items.IRON_NUGGET, 3).apply(count(1, 5)))
                        .with(item(me("edhel_steel_nugget"), 2).apply(count(1, 3)))
                        .with(item(me("silver_coin"), 2).apply(count(1, 4)))
                        .with(item(Items.LEATHER, 2).apply(count(1, 3)))
                        .with(item(me("noldorin_pottery_shard"), 2).apply(count(1, 2))))
                .pool(pool(1)
                        .with(item(me("noldorin_longsword")).apply(damage(0)))
                        .with(item(me("serpent_token"), 2))
                        .with(nothing(9)))
                .pool(pool(1)
                        .with(item(me("broken_feanorian_helmet")))
                        .with(item(me("broken_feanorian_chestplate")))
                        .with(item(me("broken_feanorian_boots")))
                        .with(item(me("broken_feanorian_sword")))
                        .with(item(me("broken_feanorian_spear")))
                        .with(item(me("broken_feanorian_shield")))
                        .with(nothing(54)));
    }

    private static LootTable.Builder tolFuinWatchTower() {
        return table()
                .pool(pool(between(2, 4))
                        .with(item(Items.ARROW, 4).apply(count(3, 10)))
                        .with(item(Items.BONE, 3).apply(count(1, 3)))
                        .with(item(me("silver_coin"), 3).apply(count(1, 4)))
                        .with(item(Items.IRON_NUGGET, 3).apply(count(2, 5)))
                        .with(item(Items.STRING, 2).apply(count(1, 3))))
                .pool(pool(1)
                        .with(item(me("elven_mail_coif")))
                        .with(item(me("elven_boots")))
                        .with(item(Items.BOW))
                        .with(nothing(6)));
    }
}

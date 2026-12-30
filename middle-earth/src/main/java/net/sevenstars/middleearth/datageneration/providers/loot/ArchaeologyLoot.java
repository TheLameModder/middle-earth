package net.sevenstars.middleearth.datageneration.providers.loot;

import net.minecraft.item.Items;
import net.minecraft.loot.LootTable;
import net.minecraft.registry.RegistryKey;

import java.util.function.BiConsumer;

import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.damage;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.item;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.key;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.me;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.pool;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.table;

/** What brushing the suspicious sand and gravel of our ruins and digs turns up. */
final class ArchaeologyLoot {
    private ArchaeologyLoot() {
    }

    static void digs(LootKit kit, BiConsumer<RegistryKey<LootTable>, LootTable.Builder> out) {
        out.accept(key("archaeology/barrow_downs"), barrowDowns());
        out.accept(key("archaeology/eregion"), eregion());
        out.accept(key("archaeology/himring"), himring());
        out.accept(key("archaeology/himring_silt"), himringSilt());
        out.accept(key("archaeology/misty_caves"), mistyCaves());
        out.accept(key("archaeology/sunken_ruin"), sunkenRuin());
        out.accept(key("archaeology/tol_fuin"), tolFuin());
    }

    private static LootTable.Builder barrowDowns() {
        return table()
                .pool(pool(1)
                        .with(item(Items.BONE, 16))
                        .with(item(Items.FLINT, 8))
                        .with(item(me("copper_coin"), 6))
                        .with(item(me("silver_coin"), 2))
                        .with(item(me("steel_nugget"), 6))
                        .with(item(me("silver_nugget"), 4))
                        .with(item(me("silver_cup")))
                        .with(item(me("cardolan_pottery_shard"), 2)));
    }

    private static LootTable.Builder eregion() {
        return table()
                .pool(pool(1)
                        .with(item(me("noldorin_pottery_shard"), 26))
                        .with(item(me("noldorin_mosaic_tile"), 18))
                        .with(item(me("copper_coin"), 6))
                        .with(item(me("silver_coin")))
                        .with(item(me("silver_nugget"), 8))
                        .with(item(me("edhel_steel_nugget"), 6))
                        .with(item(me("quartz_shard"), 6))
                        .with(item(me("citrine_shard"), 5))
                        .with(item(me("raw_sapphire"), 2))
                        .with(item(me("raw_beryl"), 2))
                        .with(item(me("raw_moonstone"), 2))
                        .with(item(me("raw_opal")))
                        .with(item(me("eregion_seal"), 3))
                        .with(item(me("broken_eregion_helmet")))
                        .with(item(me("broken_eregion_boots")))
                        .with(item(me("broken_eregion_sword")))
                        .with(item(me("broken_eregion_spear")))
                        .with(item(me("eregion_pottery_shard"), 4)));
    }

    private static LootTable.Builder himring() {
        return table()
                .pool(pool(1)
                        .with(item(me("noldorin_pottery_shard"), 30))
                        .with(item(me("noldorin_mosaic_tile"), 22))
                        .with(item(me("silver_coin"), 10))
                        .with(item(Items.BONE, 6))
                        .with(item(me("feanorian_star_brooch"), 5))
                        .with(item(me("noldorin_longsword")).apply(damage(0)))
                        .with(item(me("feanorean_pottery_shard"), 3)));
    }

    private static LootTable.Builder himringSilt() {
        return table()
                .pool(pool(1)
                        .with(item(me("noldorin_pottery_shard"), 30))
                        .with(item(me("noldorin_mosaic_tile"), 22))
                        .with(item(me("copper_coin"), 12))
                        .with(item(me("silver_coin"), 8))
                        .with(item(Items.BONE, 10))
                        .with(item(me("feanorian_star_brooch")))
                        .with(item(me("feanorean_pottery_shard"), 3)));
    }

    private static LootTable.Builder mistyCaves() {
        return table()
                .pool(pool(1)
                        .with(item(Items.COBBLESTONE, 10))
                        .with(item(Items.COAL, 8))
                        .with(item(Items.IRON_NUGGET, 6))
                        .with(item(me("khazad_steel_nugget"), 6))
                        .with(item(me("copper_coin"), 6))
                        .with(item(me("silver_coin")))
                        .with(item(me("raw_hadorite"), 2))
                        .with(item(me("raw_onyx"), 2))
                        .with(item(me("raw_ruby")))
                        .with(item(me("dwarven_pottery_shard"), 2)));
    }

    private static LootTable.Builder sunkenRuin() {
        return table()
                .pool(pool(1)
                        .with(item(me("noldorin_pottery_shard"), 30))
                        .with(item(me("noldorin_mosaic_tile"), 22))
                        .with(item(me("silver_coin"), 10))
                        .with(item(Items.BONE, 6))
                        .with(item(me("golden_flower_clasp"), 5))
                        .with(item(me("broken_feanorian_helmet"), 2))
                        .with(item(me("broken_feanorian_chestplate")))
                        .with(item(me("broken_feanorian_leggings")))
                        .with(item(me("broken_feanorian_boots"), 2))
                        .with(item(me("broken_feanorian_sword")))
                        .with(item(me("broken_feanorian_spear")))
                        .with(item(me("broken_feanorian_shield")))
                        .with(item(me("noldorin_longsword")).apply(damage(0))));
    }

    private static LootTable.Builder tolFuin() {
        return table()
                .pool(pool(1)
                        .with(item(me("noldorin_pottery_shard"), 30))
                        .with(item(me("noldorin_mosaic_tile"), 22))
                        .with(item(me("silver_coin"), 10))
                        .with(item(Items.BONE, 6))
                        .with(item(me("serpent_token"), 5))
                        .with(item(me("noldorin_longsword")).apply(damage(0)))
                        .with(item(me("broken_feanorian_helmet")))
                        .with(item(me("broken_feanorian_boots")))
                        .with(item(me("broken_feanorian_sword")))
                        .with(item(me("broken_feanorian_spear"))));
    }
}

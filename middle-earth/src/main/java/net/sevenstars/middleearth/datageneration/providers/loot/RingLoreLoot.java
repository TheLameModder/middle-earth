package net.sevenstars.middleearth.datageneration.providers.loot;

import net.minecraft.loot.LootTable;
import net.minecraft.registry.RegistryKey;
import net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME;

import java.util.function.BiConsumer;

import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.chance;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.inscriptionWord;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.item;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.key;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.loreTome;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.lorePage;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.me;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.nothing;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.pool;
import static net.sevenstars.middleearth.datageneration.providers.loot.LootKit.table;

/** The inscription scrolls, lore pages and tomes found in chests of the settlements and ruins. */
final class RingLoreLoot {
    private RingLoreLoot() {
    }

    static void chests(LootKit kit, BiConsumer<RegistryKey<LootTable>, LootTable.Builder> out) {
        out.accept(key("ring_lore/bandits"), bandits());
        out.accept(key("ring_lore/barrow_downs"), barrowDowns());
        out.accept(key("ring_lore/longbeards"), longbeards());
        out.accept(key("ring_lore/ruins/andesite_tower"), ruinsAndesiteTower(kit));
        out.accept(key("ring_lore/ruins/dolomite_arch"), ruinsDolomiteArch(kit));
        out.accept(key("ring_lore/ruins/dolomite_house"), ruinsDolomiteHouse(kit));
        out.accept(key("ring_lore/ruins/granite"), ruinsGranite());
        out.accept(key("ring_lore/ruins/granite_arch"), ruinsGraniteArch());
        out.accept(key("ring_lore/ruins/granite_tower"), ruinsGraniteTower());
        out.accept(key("ring_lore/ruins/limestone"), ruinsLimestone(kit));
        out.accept(key("ring_lore/ruins/limestone_well"), ruinsLimestoneWell(kit));
        out.accept(key("ring_lore/ruins/mordor"), ruinsMordor());
    }

    private static LootTable.Builder bandits() {
        return table()
                .pool(pool(1)
                        .with(item(me("inscription_scroll"), 100).apply(inscriptionWord()))
                        .with(nothing(190)));
    }

    private static LootTable.Builder barrowDowns() {
        return table()
                .pool(pool(1)
                        .with(item(me("inscription_scroll"), 100).apply(inscriptionWord()))
                        .with(nothing(190)));
    }

    private static LootTable.Builder longbeards() {
        return table()
                .pool(pool(1)
                        .with(item(me("inscription_scroll"), 100).apply(inscriptionWord()))
                        .with(nothing(190)));
    }

    private static LootTable.Builder ruinsAndesiteTower(LootKit kit) {
        return table()
                .pool(pool(1)
                        .with(item(me("inscription_scroll"), 100).apply(inscriptionWord()))
                        .with(nothing(190)))
                .pool(pool(1)
                        .with(item(me("lost_lore_page"), 3).apply(lorePage("of_purging_the_dross")))
                        .with(item(me("lost_lore_page"), 3).apply(lorePage("of_flaws_and_fetters")))
                        .with(item(me("lost_lore_page"), 3).apply(lorePage("fate_of_the_nine")))
                        .with(nothing(61)))
                .pool(pool(1)
                        .conditionally(chance(0.03F))
                        .conditionally(kit.inBiome(BiomeKeyRegistryME.OLD_ANGMAR))
                        .with(item(me("ring_lore_tome")).apply(loreTome("forbidden_arts_and_knowledge"))));
    }

    private static LootTable.Builder ruinsDolomiteArch(LootKit kit) {
        return table()
                .pool(pool(1)
                        .with(item(me("inscription_scroll"), 100).apply(inscriptionWord()))
                        .with(nothing(190)))
                .pool(pool(1)
                        .with(item(me("lost_lore_page"), 3).apply(lorePage("of_metals_refined")))
                        .with(item(me("lost_lore_page"), 3).apply(lorePage("the_shaping_song")))
                        .with(nothing(64)))
                .pool(pool(1)
                        .conditionally(chance(0.03F))
                        .conditionally(kit.inBiome(BiomeKeyRegistryME.EREGION))
                        .with(item(me("ring_lore_tome")).apply(loreTome("craft_of_the_mirdain"))));
    }

    private static LootTable.Builder ruinsDolomiteHouse(LootKit kit) {
        return table()
                .pool(pool(1)
                        .with(item(me("inscription_scroll"), 100).apply(inscriptionWord()))
                        .with(nothing(190)))
                .pool(pool(1)
                        .with(item(me("lost_lore_page"), 3).apply(lorePage("the_sindarin_mode")))
                        .with(item(me("lost_lore_page"), 3).apply(lorePage("of_stones_set_in_rings")))
                        .with(nothing(64)))
                .pool(pool(1)
                        .conditionally(chance(0.03F))
                        .conditionally(kit.inBiome(BiomeKeyRegistryME.EREGION))
                        .with(item(me("ring_lore_tome")).apply(loreTome("craft_of_the_mirdain"))));
    }

    private static LootTable.Builder ruinsGranite() {
        return table()
                .pool(pool(1)
                        .with(item(me("inscription_scroll"), 100).apply(inscriptionWord()))
                        .with(nothing(190)));
    }

    private static LootTable.Builder ruinsGraniteArch() {
        return table()
                .pool(pool(1)
                        .with(item(me("inscription_scroll"), 100).apply(inscriptionWord()))
                        .with(nothing(190)));
    }

    private static LootTable.Builder ruinsGraniteTower() {
        return table()
                .pool(pool(1)
                        .with(item(me("inscription_scroll"), 100).apply(inscriptionWord()))
                        .with(nothing(190)));
    }

    private static LootTable.Builder ruinsLimestone(LootKit kit) {
        return table()
                .pool(pool(1)
                        .with(item(me("inscription_scroll"), 100).apply(inscriptionWord()))
                        .with(nothing(190)))
                .pool(pool(1)
                        .with(item(me("lost_lore_page"), 3).apply(lorePage("the_runes_of_narvi")))
                        .with(item(me("lost_lore_page"), 3).apply(lorePage("fate_of_the_three")))
                        .with(item(me("lost_lore_page"), 3).apply(lorePage("fate_of_the_seven")))
                        .with(nothing(61)))
                .pool(pool(1)
                        .conditionally(chance(0.03F))
                        .conditionally(kit.inBiome(BiomeKeyRegistryME.EREGION))
                        .with(item(me("ring_lore_tome")).apply(loreTome("craft_of_the_mirdain"))));
    }

    private static LootTable.Builder ruinsLimestoneWell(LootKit kit) {
        return table()
                .pool(pool(1)
                        .with(item(me("inscription_scroll"), 100).apply(inscriptionWord()))
                        .with(nothing(190)))
                .pool(pool(1)
                        .with(item(me("lost_lore_page"), 3).apply(lorePage("the_runes_of_narvi")))
                        .with(item(me("lost_lore_page"), 3).apply(lorePage("fate_of_the_three")))
                        .with(item(me("lost_lore_page"), 3).apply(lorePage("fate_of_the_seven")))
                        .with(nothing(61)))
                .pool(pool(1)
                        .conditionally(chance(0.03F))
                        .conditionally(kit.inBiome(BiomeKeyRegistryME.EREGION))
                        .with(item(me("ring_lore_tome")).apply(loreTome("craft_of_the_mirdain"))));
    }

    private static LootTable.Builder ruinsMordor() {
        return table()
                .pool(pool(1)
                        .with(item(me("inscription_scroll"), 100).apply(inscriptionWord()))
                        .with(nothing(190)))
                .pool(pool(1)
                        .with(item(me("lost_lore_page"), 3).apply(lorePage("of_fea_bound")))
                        .with(item(me("lost_lore_page"), 3).apply(lorePage("the_adunaic_mode")))
                        .with(item(me("lost_lore_page"), 3).apply(lorePage("the_black_tongue")))
                        .with(item(me("lost_lore_page"), 3).apply(lorePage("the_one")))
                        .with(nothing(58)))
                .pool(pool(1)
                        .conditionally(chance(0.03F))
                        .with(item(me("ring_lore_tome")).apply(loreTome("forbidden_arts_and_knowledge"))));
    }
}

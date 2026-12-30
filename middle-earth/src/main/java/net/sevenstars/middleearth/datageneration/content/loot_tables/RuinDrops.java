package net.sevenstars.middleearth.datageneration.content.loot_tables;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.sevenstars.middleearth.features.building.StoneBlockSetRegistryME;
import net.sevenstars.middleearth.features.ruinworks.station.RuinStations;
import net.sevenstars.middleearth.item.ResourceItemsME;

import java.util.List;

/**
 * What the ruined smithing stations give back when broken, stage by stage. A cracked station gives rubble and a little
 * steel; a patched one gives more stone and better metal. Only the main part of each station drops.
 */
public final class RuinDrops {
    /** One roll: the item and its count range, when the station's block state matches every property listed. */
    public record Yield(List<String> state, Item item, int min, int max) {}

    public record Ruin(Block station, List<Yield> yields) {}

    private static final String CRACKED = "stage=cracked", PATCHED = "stage=patched";
    private static final String LOWER = "upper=false", HEARTH = "cell=hearth";

    public static final List<Ruin> RUINS = List.of(
        forge(RuinStations.RUINED_DWARVEN_FORGE, ResourceItemsME.KHAZAD_STEEL_NUGGET),
        forge(RuinStations.RUINED_ELVEN_FORGE, ResourceItemsME.EDHEL_STEEL_NUGGET),
        foundry(RuinStations.RUINED_DWARVEN_FOUNDRY, StoneBlockSetRegistryME.DOLOMITE_SET.smoothBlocks.base().asItem(), ResourceItemsME.KHAZAD_STEEL_NUGGET),
        foundry(RuinStations.RUINED_ELVEN_FOUNDRY, StoneBlockSetRegistryME.DIORITE_SET.smoothBlocks.base().asItem(), ResourceItemsME.EDHEL_STEEL_NUGGET),
        anvil(RuinStations.RUINED_DWARVEN_TREATED_ANVIL, ResourceItemsME.KHAZAD_STEEL_NUGGET, ResourceItemsME.KHAZAD_STEEL_INGOT),
        anvil(RuinStations.RUINED_ELVEN_TREATED_ANVIL, ResourceItemsME.EDHEL_STEEL_NUGGET, ResourceItemsME.EDHEL_STEEL_INGOT));

    private RuinDrops() {}

    private static Ruin forge(Block station, Item nugget) {
        return new Ruin(station, List.of(
            new Yield(List.of(LOWER, CRACKED), Items.STONE_BRICKS, 2, 3), new Yield(List.of(LOWER, CRACKED), nugget, 1, 1),
            new Yield(List.of(LOWER, PATCHED), Items.STONE_BRICKS, 4, 6), new Yield(List.of(LOWER, PATCHED), nugget, 1, 1)));
    }

    private static Ruin foundry(Block station, Item smoothStone, Item nugget) {
        return new Ruin(station, List.of(
            new Yield(List.of(HEARTH, CRACKED), Items.BRICK, 2, 4), new Yield(List.of(HEARTH, CRACKED), smoothStone, 1, 3),
            new Yield(List.of(HEARTH, CRACKED), nugget, 1, 1), new Yield(List.of(HEARTH, PATCHED), smoothStone, 8, 8),
            new Yield(List.of(HEARTH, PATCHED), Items.BRICK, 4, 4), new Yield(List.of(HEARTH, PATCHED), Items.IRON_CHAIN, 1, 1)));
    }

    private static Ruin anvil(Block station, Item nugget, Item ingot) {
        return new Ruin(station, List.of(
            new Yield(List.of(CRACKED), Items.STONE_BRICKS, 1, 2), new Yield(List.of(CRACKED), nugget, 1, 1),
            new Yield(List.of(PATCHED), Items.STONE_BRICKS, 1, 2), new Yield(List.of(PATCHED), ingot, 4, 4)));
    }
}

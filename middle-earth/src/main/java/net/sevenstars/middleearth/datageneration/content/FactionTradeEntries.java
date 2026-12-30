package net.sevenstars.middleearth.datageneration.content;

import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.world.economy.FactionTrade;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What each faction sells cheap and pays dear for, as item ids or #tags. */
public final class FactionTradeEntries {
    private FactionTradeEntries() {}

    public static Map<Identifier, FactionTrade> entries() {
        Map<Identifier, FactionTrade> trades = new LinkedHashMap<>();
        // Hunters and raiders: furs, bones and weapons out; food, cloth, wood and precious metal in
        trades.put(MiddleEarth.id("gundabad"), new FactionTrade(MiddleEarth.id("hobgoblin_tribes.gundabad"), List.of(
                "middle-earth:fur", "middle-earth:black_fur", "middle-earth:brown_fur", "middle-earth:gray_fur", "middle-earth:tan_fur",
                "middle-earth:white_fur", "middle-earth:fang", "middle-earth:dirty_bone", "middle-earth:spider_stinger", "minecraft:bone",
                "#minecraft:swords", "#minecraft:axes", "#c:armors"), List.of(
                "#c:foods", "#minecraft:wool", "#minecraft:logs", "#minecraft:planks", "middle-earth:fabric",
                "middle-earth:raw_silver", "middle-earth:silver_ingot", "minecraft:raw_gold", "minecraft:gold_ingot")));
        // Miners and smiths: ore, metal, stone, gems and arms out; food, wool, wood and leather in
        trades.put(MiddleEarth.id("longbeards"), new FactionTrade(MiddleEarth.id("longbeards.erebor"), List.of(
                "#c:ores", "#c:raw_materials", "#c:ingots", "#c:stones", "#c:cobblestones",
                "#c:gems", "#minecraft:swords", "#minecraft:axes", "#c:armors"), List.of(
                "#c:foods", "#minecraft:wool", "#minecraft:logs", "#minecraft:planks", "minecraft:leather")));
        return trades;
    }
}

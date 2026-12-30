package net.sevenstars.middleearth.datageneration.content;

import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.world.economy.ItemValueList;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The hand-set base values in copper, by item id or #tag, that every other price is rolled up from, and the mithril
 * goods nobody will buy or sell.
 */
public final class ItemValueEntries {
    private static final List<String> UNSELLABLE = List.of(
            "middle-earth:raw_mithril", "middle-earth:raw_mithril_block", "middle-earth:medgon_mithril_ore",
            "middle-earth:mithril_ingot", "middle-earth:mithril_nugget", "middle-earth:mithril_block",
            "middle-earth:mithril_axe", "middle-earth:mithril_chisel", "middle-earth:mithril_hoe",
            "middle-earth:mithril_pickaxe", "middle-earth:mithril_shovel", "middle-earth:mithril_smithing_hammer",
            "middle-earth:thikil_mahalul_ingot", "middle-earth:thikil_mahalul_nugget", "middle-earth:thikil_mahalul_block");

    private ItemValueEntries() {}

    public static Map<Identifier, ItemValueList> entries() {
        return Map.of(MiddleEarth.id("anchors"), new ItemValueList(anchors(), UNSELLABLE, false));
    }

    private static Map<String, Double> anchors() {
        Map<String, Double> values = new LinkedHashMap<>();
        gathered(values);
        oresAndGems(values);
        crops(values);
        animalGoods(values);
        return values;
    }

    // Earth and plants gathered by hand
    private static void gathered(Map<String, Double> values) {
        values.put("#c:cobblestones", 0.1);
        values.put("minecraft:sand", 0.1);
        values.put("minecraft:red_sand", 0.1);
        values.put("minecraft:gravel", 0.1);
        values.put("minecraft:clay_ball", 0.25);
        values.put("minecraft:flint", 0.1);
        values.put("#minecraft:logs", 1.0);
        values.put("minecraft:bamboo", 0.1);
        values.put("minecraft:sugar_cane", 0.25);
        values.put("minecraft:cactus", 0.2);
        values.put("minecraft:vine", 0.1);
        values.put("middle-earth:pebble", 0.05);
        values.put("middle-earth:pinecone", 0.05);
        values.put("middle-earth:straw", 0.1);
        values.put("middle-earth:ash", 0.1);
    }

    private static void oresAndGems(Map<String, Double> values) {
        values.put("minecraft:coal", 0.5);
        values.put("minecraft:raw_copper", 1.0);
        values.put("minecraft:raw_iron", 3.0);
        values.put("minecraft:raw_gold", 15.0);
        values.put("minecraft:lapis_lazuli", 2.0);
        values.put("minecraft:redstone", 1.0);
        values.put("minecraft:quartz", 2.0);
        values.put("minecraft:amethyst_shard", 3.0);
        values.put("minecraft:emerald", 30.0);
        values.put("minecraft:diamond", 60.0);
        values.put("minecraft:glowstone_dust", 1.0);
        values.put("minecraft:obsidian", 1.0);
        values.put("middle-earth:raw_tin", 1.5);
        values.put("middle-earth:raw_lead", 1.5);
        values.put("middle-earth:raw_silver", 8.0);
        values.put("middle-earth:quartz_shard", 2.0);
        values.put("middle-earth:citrine_shard", 3.0);
        values.put("middle-earth:red_agate_shard", 3.0);
        values.put("middle-earth:raw_beryl", 20.0);
        values.put("middle-earth:raw_onyx", 25.0);
        values.put("middle-earth:raw_moonstone", 40.0);
        values.put("middle-earth:raw_opal", 50.0);
        values.put("middle-earth:raw_ruby", 60.0);
        values.put("middle-earth:raw_sapphire", 60.0);
        values.put("middle-earth:raw_hadorite", 80.0);
        values.put("middle-earth:raw_adamant", 240.0);
    }

    private static void crops(Map<String, Double> values) {
        values.put("minecraft:wheat", 0.25);
        values.put("minecraft:wheat_seeds", 0.05);
        values.put("minecraft:carrot", 0.25);
        values.put("minecraft:potato", 0.25);
        values.put("minecraft:beetroot", 0.25);
        values.put("minecraft:beetroot_seeds", 0.05);
        values.put("minecraft:melon_slice", 0.1);
        values.put("minecraft:pumpkin", 0.5);
        values.put("minecraft:sweet_berries", 0.2);
        values.put("minecraft:apple", 0.5);
        values.put("minecraft:cocoa_beans", 0.5);
        values.put("minecraft:brown_mushroom", 0.2);
        values.put("minecraft:red_mushroom", 0.2);
        values.put("middle-earth:truffle", 3.0);
        values.put("minecraft:kelp", 0.05);
        values.put("middle-earth:tomato", 0.3);
        values.put("middle-earth:bell_pepper", 0.3);
        values.put("middle-earth:cucumber", 0.3);
        values.put("middle-earth:lettuce", 0.3);
        values.put("middle-earth:onion", 0.3);
        values.put("middle-earth:leek", 0.3);
        values.put("middle-earth:garlic", 0.3);
        values.put("middle-earth:strawberries", 0.25);
        values.put("middle-earth:tough_berries", 0.15);
        values.put("middle-earth:flax", 0.25);
        values.put("middle-earth:pipeweed", 0.5);
        values.put("middle-earth:dried_pipeweed", 1.0);
        values.put("middle-earth:tomato_seeds", 0.05);
        values.put("middle-earth:bell_pepper_seeds", 0.05);
        values.put("middle-earth:cucumber_seeds", 0.05);
        values.put("middle-earth:lettuce_seeds", 0.05);
        values.put("middle-earth:flax_seeds", 0.05);
        values.put("middle-earth:pipeweed_seeds", 0.1);
    }

    private static void animalGoods(Map<String, Double> values) {
        values.put("minecraft:beef", 1.0);
        values.put("minecraft:porkchop", 1.0);
        values.put("minecraft:mutton", 0.75);
        values.put("minecraft:chicken", 0.75);
        values.put("minecraft:rabbit", 0.5);
        values.put("minecraft:cod", 0.5);
        values.put("minecraft:salmon", 0.6);
        values.put("minecraft:leather", 2.0);
        values.put("minecraft:rabbit_hide", 0.5);
        values.put("#minecraft:wool", 1.0);
        values.put("minecraft:feather", 0.2);
        values.put("minecraft:egg", 0.2);
        values.put("minecraft:bone", 0.2);
        values.put("minecraft:string", 0.25);
        values.put("minecraft:spider_eye", 0.25);
        values.put("minecraft:ink_sac", 0.3);
        values.put("minecraft:honeycomb", 0.5);
        values.put("minecraft:gunpowder", 1.0);
        values.put("minecraft:slime_ball", 1.0);
        values.put("middle-earth:raw_horse", 1.0);
        values.put("middle-earth:fur", 2.0);
        values.put("middle-earth:black_fur", 2.0);
        values.put("middle-earth:brown_fur", 2.0);
        values.put("middle-earth:gray_fur", 2.0);
        values.put("middle-earth:tan_fur", 2.0);
        values.put("middle-earth:white_fur", 2.0);
        values.put("middle-earth:fang", 0.5);
        values.put("middle-earth:dirty_bone", 0.1);
        values.put("middle-earth:spider_stinger", 0.5);
        values.put("middle-earth:swan_feather", 0.5);
    }
}

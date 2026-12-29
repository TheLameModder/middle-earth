package net.sevenstars.middleearth.registries;

import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class RegistryAliasesME {
    public record Alias(Registry registry, String name) {}
    public record ManualAlias(Registry registry, String oldName, String newName) {}

    public static List<Alias> aliases = new ArrayList<>(){
        {
        }
    };

    /** Renames inside the current mod id: both middle-earth:old and me:old point at middle-earth:new. */
    public static List<ManualAlias> renamedAliases = new ArrayList<>(){
        {
            // The brewer's table showpiece was dropped; a placed one becomes a keg.
            add(new ManualAlias(Registries.BLOCK, "alcohol_table", "keg"));
            add(new ManualAlias(Registries.ITEM, "alcohol_table", "keg"));
            // Gem rework: the old gem items became the raw gems.
            add(new ManualAlias(Registries.ITEM, "adamant", "raw_adamant"));
            add(new ManualAlias(Registries.ITEM, "ruby", "raw_ruby"));
            add(new ManualAlias(Registries.ITEM, "sapphire", "raw_sapphire"));
            // The lapidary lamps became the focused lamps.
            add(new ManualAlias(Registries.ITEM, "refraction_lamp", "citrine_bullseye_lamp"));
            add(new ManualAlias(Registries.ITEM, "edhel_beam_lamp", "mirdain_beam_lamp"));
            // The heaps of leavings on old ruin floors were dropped; a placed heap becomes a buried dig spot, and a
            // carried one its disturbed ground.
            add(new ManualAlias(Registries.BLOCK, "rubble_pile", "buried_gravel"));
            add(new ManualAlias(Registries.ITEM, "rubble_pile", "disturbed_gravel"));
            for (String heap : List.of("bone_wreckage", "rotted_crate_pile", "broken_urn_pile")) {
                add(new ManualAlias(Registries.BLOCK, heap, "buried_dirt"));
                add(new ManualAlias(Registries.ITEM, heap, "disturbed_dirt"));
            }
            // The sunken Noldor and Second Age Lindon gear gave way to the Fëanorean and Eregion relic sets; old
            // pieces become the broken pieces that replace them.
            add(new ManualAlias(Registries.ITEM, "sunk_noldor_helmet", "broken_feanorian_helmet"));
            add(new ManualAlias(Registries.ITEM, "sunk_noldor_chestplate", "broken_feanorian_chestplate"));
            add(new ManualAlias(Registries.ITEM, "sunk_noldor_leggings", "broken_feanorian_leggings"));
            add(new ManualAlias(Registries.ITEM, "sunk_noldor_boots", "broken_feanorian_boots"));
            add(new ManualAlias(Registries.ITEM, "second_age_lindon_helmet", "broken_eregion_helmet"));
            add(new ManualAlias(Registries.ITEM, "second_age_lindon_chestplate", "broken_eregion_chestplate"));
            add(new ManualAlias(Registries.ITEM, "second_age_lindon_leggings", "broken_eregion_leggings"));
            add(new ManualAlias(Registries.ITEM, "second_age_lindon_boots", "broken_eregion_boots"));
            add(new ManualAlias(Registries.ITEM, "second_age_lindon_cape", "broken_eregion_cloak"));
            // The old gem ores are no longer items; stacks of them become their gem.
            add(new ManualAlias(Registries.ITEM, "nurgon_emerald_ore", "raw_beryl"));
            add(new ManualAlias(Registries.ITEM, "nurgon_ruby_ore", "raw_ruby"));
            add(new ManualAlias(Registries.ITEM, "nurgon_sapphire_ore", "raw_sapphire"));
            add(new ManualAlias(Registries.ITEM, "medgon_adamant_ore", "raw_adamant"));
            add(new ManualAlias(Registries.ITEM, "medgon_emerald_ore", "raw_beryl"));
            add(new ManualAlias(Registries.ITEM, "medgon_ruby_ore", "raw_ruby"));
            add(new ManualAlias(Registries.ITEM, "medgon_sapphire_ore", "raw_sapphire"));
        }
    };

    /** A dropped block whose placed blocks and stacks become another, which may be vanilla's. */
    public record RemovedAlias(String oldName, Identifier newId) {}

    private static final List<String> VANILLA_GROUNDS = List.of("stone", "deepslate", "calcite", "diorite", "smooth_basalt");

    // the flecked stones, as fleck then ground rock: each becomes the rock it lay in
    private static final String[] FLECKED = {
            "arenite", "ashenstone", "arenite", "deepslate", "sandstone", "arenite", "arenite", "slate", "arenite", "stone",
            "travertine", "arenite", "ashenstone", "calcite", "ashenstone", "deepslate", "ashenstone", "diorite",
            "granite", "ashenstone", "limestone", "ashenstone", "sandstone", "ashenstone", "ashenstone", "slate",
            "smooth_basalt", "ashenstone", "ashenstone", "stone", "travertine", "ashenstone", "khagalaban", "blue_tuff",
            "blue_tuff", "stone", "hematite", "burzulaban", "burzulaban", "stone", "chalk", "calcite", "calcite", "deepslate",
            "calcite", "diorite", "galonn", "calcite", "granite", "calcite", "calcite", "slate", "calcite", "stone",
            "limestone", "chalk", "chalk", "slate", "chalk", "stone", "ironstone", "deepslate", "nurgon", "deepslate",
            "deepslate", "slate", "smooth_basalt", "deepslate", "deepslate", "stone", "granite", "diorite", "diorite", "stone",
            "gabbro", "slate", "gabbro", "stone", "galonn", "khagalaban", "limestone", "galonn", "galonn", "slate",
            "galonn", "stone", "granite", "slate", "granite", "smooth_basalt", "granite", "stone", "hematite", "stone",
            "ironstone", "slate", "ironstone", "stone", "limestone", "khagalaban", "khagalaban", "stone", "limestone", "slate",
            "limestone", "stone", "travertine", "limestone", "medgon", "nurgon", "sandstone", "slate", "sandstone", "stone",
            "smooth_basalt", "slate", "slate", "stone", "smooth_basalt", "stone", "travertine", "stone"};

    /** Dropped blocks, for both the block and its item. */
    public static final List<RemovedAlias> removedBlocks = new ArrayList<>() {
        {
            for (int i = 0; i < FLECKED.length; i += 2) {
                String ground = FLECKED[i + 1];
                add(new RemovedAlias(FLECKED[i] + "_flecked_" + ground,
                        VANILLA_GROUNDS.contains(ground) ? Identifier.ofVanilla(ground) : MiddleEarth.id(ground)));
            }
            for (String rock : List.of("jadeite", "khagalaban")) {
                add(new RemovedAlias(rock + "_gravel", Identifier.ofVanilla("gravel")));
                add(new RemovedAlias(rock + "_gravel_layer", MiddleEarth.id("gravel_layer")));
            }
            // the Shire field mushroom was folded into the white mushroom, which now grows in the open too
            add(new RemovedAlias("field_mushroom", MiddleEarth.id("white_mushroom")));
        }
    };

    /**
     * Renamed biomes, old name to new. Biomes are loaded per world rather than at start-up, so these are added to the
     * biome registry each time one is set up; saved chunks keep their biomes under the new names.
     */
    public static final Map<String, String> renamedBiomes = Map.of(
            "himling_slopes", "himring_slopes",
            "himling_crown", "himring_crown");

    public static List<ManualAlias> manualAliases = new ArrayList<>(){
        {
            add(new ManualAlias(Registries.ITEM, "strawberry", "strawberries"));
            add(new ManualAlias(Registries.ITEM, "coffee_cherries", "coffee_berries"));

            add(new ManualAlias(Registries.ITEM, "hanging_cobweb", "hanging_webs"));
            add(new ManualAlias(Registries.BLOCK, "hanging_cobweb", "hanging_webs"));

            add(new ManualAlias(Registries.BLOCK, "mirkwood_vines_plant", "mirkwood_vines"));

            add(new ManualAlias(Registries.BLOCK, "mossy_stone_brick_vertical_slab", "mossy_stone_brick_vertical_slab"));
            add(new ManualAlias(Registries.ITEM, "mossy_stone_brick_vertical_slab", "mossy_stone_brick_vertical_slab"));

            add(new ManualAlias(Registries.BLOCK, "polished_blackstone_brick_vertical_slab", "polished_blackstone_brick_vertical_slab"));
            add(new ManualAlias(Registries.ITEM, "polished_blackstone_brick_vertical_slab", "polished_blackstone_brick_vertical_slab"));

            add(new ManualAlias(Registries.BLOCK, "deepslate_brick_vertical_slab", "deepslate_brick_vertical_slab"));
            add(new ManualAlias(Registries.ITEM, "deepslate_brick_vertical_slab", "deepslate_brick_vertical_slab"));

            add(new ManualAlias(Registries.BLOCK, "tuff_brick_vertical_slab", "tuff_brick_vertical_slab"));
            add(new ManualAlias(Registries.ITEM, "tuff_brick_vertical_slab", "tuff_brick_vertical_slab"));

            add(new ManualAlias(Registries.BLOCK, "brick_vertical_slab", "brick_vertical_slab"));
            add(new ManualAlias(Registries.ITEM, "brick_vertical_slab", "brick_vertical_slab"));

            add(new ManualAlias(Registries.BLOCK, "mud_brick_vertical_slab", "mud_brick_vertical_slab"));
            add(new ManualAlias(Registries.ITEM, "mud_brick_vertical_slab", "mud_brick_vertical_slab"));

            add(new ManualAlias(Registries.BLOCK, "stone_brick_vertical_slab", "stone_brick_vertical_slab"));
            add(new ManualAlias(Registries.ITEM, "stone_brick_vertical_slab", "stone_brick_vertical_slab"));

            add(new ManualAlias(Registries.BLOCK, "deepslate_tile_vertical_slab", "deepslate_tile_vertical_slab"));
            add(new ManualAlias(Registries.ITEM, "deepslate_tile_vertical_slab", "deepslate_tile_vertical_slab"));

            add(new ManualAlias(Registries.BLOCK, "end_stone_brick_vertical_slab", "end_stone_brick_vertical_slab"));
            add(new ManualAlias(Registries.ITEM, "end_stone_brick_vertical_slab", "end_stone_brick_vertical_slab"));

            add(new ManualAlias(Registries.BLOCK, "prismarine_brick_vertical_slab", "prismarine_brick_vertical_slab"));
            add(new ManualAlias(Registries.ITEM, "prismarine_brick_vertical_slab", "prismarine_brick_vertical_slab"));

            add(new ManualAlias(Registries.BLOCK, "nether_brick_vertical_slab", "nether_brick_vertical_slab"));
            add(new ManualAlias(Registries.ITEM, "nether_brick_vertical_slab", "nether_brick_vertical_slab"));

            add(new ManualAlias(Registries.BLOCK, "red_nether_brick_vertical_slab", "red_nether_brick_vertical_slab"));
            add(new ManualAlias(Registries.ITEM, "red_nether_brick_vertical_slab", "red_nether_brick_vertical_slab"));
            
            add(new ManualAlias(Registries.BLOCK, "ashen_stone", "ashenstone"));
            add(new ManualAlias(Registries.ITEM, "ashen_stone", "ashenstone"));

            add(new ManualAlias(Registries.BLOCK, "ashen_stone_slab", "ashenstone_slab"));
            add(new ManualAlias(Registries.ITEM, "ashen_stone_slab", "ashenstone_slab"));

            add(new ManualAlias(Registries.BLOCK, "ashen_stone_vertical_slab", "ashenstone_vertical_slab"));
            add(new ManualAlias(Registries.ITEM, "ashen_stone_vertical_slab", "ashenstone_vertical_slab"));

            add(new ManualAlias(Registries.BLOCK, "ashen_stone_stairs", "ashenstone_stairs"));
            add(new ManualAlias(Registries.ITEM, "ashen_stone_stairs", "ashenstone_stairs"));

            add(new ManualAlias(Registries.BLOCK, "ashen_stone_wall", "ashenstone_wall"));
            add(new ManualAlias(Registries.ITEM, "ashen_stone_wall", "ashenstone_wall"));

            add(new ManualAlias(Registries.BLOCK, "ashen_stone_button", "ashenstone_button"));
            add(new ManualAlias(Registries.ITEM, "ashen_stone_button", "ashenstone_button"));

            add(new ManualAlias(Registries.BLOCK, "ashen_stone_rocks", "ashenstone_rocks"));
            add(new ManualAlias(Registries.ITEM, "ashen_stone_rocks", "ashenstone_rocks"));

            add(new ManualAlias(Registries.BLOCK, "ashen_stone_stool", "ashenstone_stool"));
            add(new ManualAlias(Registries.ITEM, "ashen_stone_stool", "ashenstone_stool"));

            add(new ManualAlias(Registries.BLOCK, "ashen_stone_chair", "ashenstone_chair"));
            add(new ManualAlias(Registries.ITEM, "ashen_stone_chair", "ashenstone_chair"));

            add(new ManualAlias(Registries.BLOCK, "ashen_stone_table", "ashenstone_table"));
            add(new ManualAlias(Registries.ITEM, "ashen_stone_table", "ashenstone_table"));

            add(new ManualAlias(Registries.BLOCK, "ashen_stone_trapdoor", "ashenstone_trapdoor"));
            add(new ManualAlias(Registries.ITEM, "ashen_stone_trapdoor", "ashenstone_trapdoor"));

            add(new ManualAlias(Registries.BLOCK, "ashen_cobblestone_slab", "cobbled_ashenstone_slab"));
            add(new ManualAlias(Registries.ITEM, "ashen_cobblestone_slab", "cobbled_ashenstone_slab"));

            add(new ManualAlias(Registries.BLOCK, "ashen_cobblestone_vertical_slab", "cobbled_ashenstone_vertical_slab"));
            add(new ManualAlias(Registries.ITEM, "ashen_cobblestone_vertical_slab", "cobbled_ashenstone_vertical_slab"));

            add(new ManualAlias(Registries.BLOCK, "ashen_cobblestone_wall", "cobbled_ashenstone_wall"));
            add(new ManualAlias(Registries.ITEM, "ashen_cobblestone_wall", "cobbled_ashenstone_wall"));

            add(new ManualAlias(Registries.BLOCK, "ashen_cobblestone_stairs", "cobbled_ashenstone_stairs"));
            add(new ManualAlias(Registries.ITEM, "ashen_cobblestone_stairs", "cobbled_ashenstone_stairs"));

            add(new ManualAlias(Registries.BLOCK, "polished_ashen_stone_slab", "polished_ashenstone_slab"));
            add(new ManualAlias(Registries.ITEM, "polished_ashen_stone_slab", "polished_ashenstone_slab"));

            add(new ManualAlias(Registries.BLOCK, "polished_ashen_stone_vertical_slab", "polished_ashenstone_vertical_slab"));
            add(new ManualAlias(Registries.ITEM, "polished_ashen_stone_vertical_slab", "polished_ashenstone_vertical_slab"));

            add(new ManualAlias(Registries.BLOCK, "polished_ashen_stone_stairs", "polished_ashenstone_stairs"));
            add(new ManualAlias(Registries.ITEM, "polished_ashen_stone_stairs", "polished_ashenstone_stairs"));

            add(new ManualAlias(Registries.BLOCK, "polished_ashen_stone_wall", "polished_ashenstone_wall"));
            add(new ManualAlias(Registries.ITEM, "polished_ashen_stone_wall", "polished_ashenstone_wall"));

            add(new ManualAlias(Registries.BLOCK, "wattle_and_brick_cross", "wattle_and_brick_cross"));
            add(new ManualAlias(Registries.ITEM, "wattle_and_brick_cross", "wattle_and_brick_cross"));

            add(new ManualAlias(Registries.BLOCK, "wattle_and_brick_window", "wattle_and_brick_window"));
            add(new ManualAlias(Registries.ITEM, "wattle_and_brick_window", "wattle_and_brick_window"));

            add(new ManualAlias(Registries.BLOCK, "wattle_and_brick_window_pane", "wattle_and_brick_window_pane"));
            add(new ManualAlias(Registries.ITEM, "wattle_and_brick_window_pane", "wattle_and_brick_window_pane"));

            add(new ManualAlias(Registries.BLOCK, "wattle_and_brick_pillar", "wattle_and_brick_pillar"));
            add(new ManualAlias(Registries.ITEM, "wattle_and_brick_pillar", "wattle_and_brick_pillar"));

            add(new ManualAlias(Registries.BLOCK, "wattle_and_brick_left", "wattle_and_brick_left"));
            add(new ManualAlias(Registries.ITEM, "wattle_and_brick_left", "wattle_and_brick_left"));

            add(new ManualAlias(Registries.BLOCK, "wattle_and_brick_right", "wattle_and_brick_right"));
            add(new ManualAlias(Registries.ITEM, "wattle_and_brick_right", "wattle_and_brick_right"));

            add(new ManualAlias(Registries.BLOCK, "wattle_and_brick_diamond", "wattle_and_brick_diamond"));
            add(new ManualAlias(Registries.ITEM, "wattle_and_brick_diamond", "wattle_and_brick_diamond"));

            add(new ManualAlias(Registries.BLOCK, "mud_brick_round_window", "mud_brick_round_window"));
            add(new ManualAlias(Registries.ITEM, "mud_brick_round_window", "mud_brick_round_window"));

            add(new ManualAlias(Registries.BLOCK, "mud_brick_round_window_pane", "mud_brick_round_window_pane"));
            add(new ManualAlias(Registries.ITEM, "mud_brick_round_window_pane", "mud_brick_round_window_pane"));
        }
    };
}

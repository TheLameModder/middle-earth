package net.sevenstars.middleearth.block.registration;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.features.building.StoneBlockSetRegistryME;
import net.sevenstars.middleearth.features.building.sets.builders.StoneBlockSetBuilder;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The real rocks that lie where two others meet: chert in the beds of limestone and chalk. Geology asks
 * {@link #between} for the band between two rocks; rocks with no such stone meet with a clean edge.
 */
public final class StoneTransitionsME {
    /** Where rocks {@code a} and {@code b} meet, a band of {@code rock}. */
    public record Contact(String a, String b, String rock) {}

    private static final String CHERT = "chert";

    public static final List<Contact> CONTACTS = List.of(
            new Contact("limestone", "ashenstone", CHERT),
            new Contact("limestone", "chalk", CHERT),
            new Contact("limestone", "galonn", CHERT),
            new Contact("limestone", "khagalaban", CHERT),
            new Contact("limestone", "slate", CHERT),
            new Contact("limestone", "stone", CHERT),
            new Contact("travertine", "limestone", CHERT),
            new Contact("chalk", "calcite", CHERT),
            new Contact("chalk", "slate", CHERT),
            new Contact("chalk", "stone", CHERT));

    private static volatile Map<Block, Map<Block, BlockState>> byRocks;

    /** The transition stone between two rocks, or null when they have none. */
    public static BlockState between(Block a, Block b) {
        Map<Block, Map<Block, BlockState>> map = byRocks;
        if (map == null) {
            map = build();
            byRocks = map;
        }
        Map<Block, BlockState> row = map.get(a);
        return row == null ? null : row.get(b);
    }

    // built once from the registries; immutable, so worldgen threads can share it once published
    private static Map<Block, Map<Block, BlockState>> build() {
        Map<Block, Map<Block, BlockState>> built = new HashMap<>();
        for (Contact c : CONTACTS) {
            List<Block> band = rocks(c.rock());
            if (band.isEmpty()) continue;
            BlockState state = band.getFirst().getDefaultState();
            for (Block ra : rocks(c.a())) {
                for (Block rb : rocks(c.b())) {
                    built.computeIfAbsent(ra, k -> new HashMap<>()).put(rb, state);
                    built.computeIfAbsent(rb, k -> new HashMap<>()).put(ra, state);
                }
            }
        }
        Map<Block, Map<Block, BlockState>> frozen = new HashMap<>();
        built.forEach((rock, row) -> frozen.put(rock, Map.copyOf(row)));
        return Map.copyOf(frozen);
    }

    // a rock name stands for the vanilla block of that name and the base of the stone set of that name
    private static List<Block> rocks(String name) {
        List<Block> out = new ArrayList<>();
        Identifier vanilla = Identifier.ofVanilla(name);
        if (Registries.BLOCK.containsId(vanilla)) out.add(Registries.BLOCK.get(vanilla));
        for (StoneBlockSetBuilder set : StoneBlockSetRegistryME.stoneSetsList) {
            if (set.setName.equals(name) && set.baseBlocks != null && !out.contains(set.baseBlocks.base())) out.add(set.baseBlocks.base());
        }
        return out;
    }

    public static void register() {
    }

    private StoneTransitionsME() {
    }
}

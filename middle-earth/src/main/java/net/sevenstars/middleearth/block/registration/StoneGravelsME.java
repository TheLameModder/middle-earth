package net.sevenstars.middleearth.block.registration;

import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.ColoredFallingBlock;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.util.ColorCode;
import net.sevenstars.middleearth.block.special.LayersBlock;
import net.sevenstars.middleearth.features.building.StoneBlockSetRegistryME;
import net.sevenstars.middleearth.features.building.sets.builders.StoneBlockSetBuilder;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * The stone gravels and which gravel lies over which rock. Five gravels cover every rock: three of the mod's own (pale
 * chalk, tan limestone and rust ironstone), the dark ashen gravel and vanilla grey gravel. A rock listed nowhere here
 * gets vanilla gravel.
 */
public final class StoneGravelsME {
    public record Gravel(Block gravel, Block layer) {}

    // one rock under a gravel: a stone set's base block, a vanilla rock, or both where the set reuses a vanilla name
    private record Cover(Supplier<Block> gravel, Supplier<StoneBlockSetBuilder> set, Block vanillaRock) {}

    public static final List<Gravel> ALL = new ArrayList<>();
    private static volatile Map<Block, Block> byRock;

    public static final Gravel CHALK = add("chalk", 0xE4E0D7);
    public static final Gravel LIMESTONE = add("limestone", 0x93886C);
    public static final Gravel IRONSTONE = add("ironstone", 0x653E26);

    private static final Supplier<Block> PALE = CHALK::gravel, TAN = LIMESTONE::gravel, RUST = IRONSTONE::gravel;
    private static final Supplier<Block> DARK = () -> BlockRegistryME.ASHEN_GRAVEL;

    private static final List<Cover> COVERS = List.of(
            new Cover(PALE, () -> StoneBlockSetRegistryME.CHALK_SET, null),
            new Cover(PALE, () -> StoneBlockSetRegistryME.CALCITE_SET, Blocks.CALCITE),
            new Cover(PALE, () -> StoneBlockSetRegistryME.DIORITE_SET, Blocks.DIORITE),
            new Cover(PALE, () -> StoneBlockSetRegistryME.TRAVERTINE_SET, null),
            new Cover(PALE, () -> StoneBlockSetRegistryME.QUARTZITE_SET, null),
            new Cover(TAN, () -> StoneBlockSetRegistryME.LIMESTONE_SET, null),
            new Cover(TAN, () -> StoneBlockSetRegistryME.GALONN_SET, null),
            new Cover(TAN, () -> StoneBlockSetRegistryME.ARENITE_SET, null),
            new Cover(TAN, () -> StoneBlockSetRegistryME.DRIPSTONE_SET, Blocks.DRIPSTONE_BLOCK),
            new Cover(TAN, () -> null, Blocks.SANDSTONE),
            new Cover(RUST, () -> StoneBlockSetRegistryME.IRONSTONE_SET, null),
            new Cover(RUST, () -> StoneBlockSetRegistryME.HEMATITE_SET, null),
            new Cover(RUST, () -> StoneBlockSetRegistryME.BURZULABAN_SET, null),
            new Cover(RUST, () -> StoneBlockSetRegistryME.GRANITE_SET, Blocks.GRANITE),
            new Cover(DARK, () -> StoneBlockSetRegistryME.BASALT_SET, Blocks.BASALT),
            new Cover(DARK, () -> null, Blocks.SMOOTH_BASALT),
            new Cover(DARK, () -> StoneBlockSetRegistryME.BLACKSTONE_SET, Blocks.BLACKSTONE),
            new Cover(DARK, () -> StoneBlockSetRegistryME.DEEPSLATE_SET, Blocks.DEEPSLATE),
            new Cover(DARK, () -> StoneBlockSetRegistryME.NURGON_SET, null),
            new Cover(DARK, () -> StoneBlockSetRegistryME.MEDGON_SET, null),
            new Cover(DARK, () -> StoneBlockSetRegistryME.PUMICE_SET, null),
            new Cover(DARK, () -> StoneBlockSetRegistryME.ASHENSTONE_SET, null));

    private static Gravel add(String stone, int dust) {
        String name = stone + "_gravel";
        Block gravel = BlockRegistryME.registerMiscBlock(name,
                settings -> new ColoredFallingBlock(new ColorCode(dust), settings),
                AbstractBlock.Settings.copy(Blocks.GRAVEL).strength(BlockRegistryME.DIRT_STRENGTH).sounds(BlockSoundGroup.GRAVEL), false);
        Block layer = BlockRegistryME.registerMiscBlock(name + "_layer",
                settings -> new LayersBlock(settings, gravel), AbstractBlock.Settings.copy(gravel), false);
        Gravel g = new Gravel(gravel, layer);
        ALL.add(g);
        return g;
    }

    /** The gravel over this rock, or null when it takes vanilla gravel. */
    public static Block gravelFor(Block rock) {
        Map<Block, Block> map = byRock;
        if (map == null) {
            map = build();
            byRock = map;
        }
        return map.get(rock);
    }

    // built once from the registries; immutable, so worldgen threads can share it once published. A gravel or rock
    // that isn't registered yet fails here, by name, rather than as a bare null deep in worldgen
    private static Map<Block, Block> build() {
        Map<Block, Block> built = new HashMap<>();
        for (Cover c : COVERS) {
            StoneBlockSetBuilder set = c.set().get();
            String rock = set != null ? set.setName : String.valueOf(c.vanillaRock());
            Block gravel = Objects.requireNonNull(c.gravel().get(), () -> "no gravel registered for " + rock);
            if (c.vanillaRock() != null) built.put(c.vanillaRock(), gravel);
            if (set != null) {
                Block base = set.baseBlocks == null ? null : set.baseBlocks.base();
                built.put(Objects.requireNonNull(base, () -> "stone set " + rock + " has no base block"), gravel);
            }
        }
        return Map.copyOf(built);
    }

    public static void register() {
    }

    private StoneGravelsME() {
    }
}

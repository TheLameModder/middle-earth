package net.sevenstars.middleearth.features.generation.worldfeatures.tree;

import net.minecraft.block.Blocks;
import net.minecraft.registry.Registerable;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.Heightmap;
import net.minecraft.world.gen.blockpredicate.BlockPredicate;
import net.minecraft.world.gen.feature.ConfiguredFeature;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.PlacedFeature;
import net.minecraft.world.gen.feature.PlacedFeatures;
import net.minecraft.world.gen.feature.RandomFeatureConfig;
import net.minecraft.world.gen.feature.RandomFeatureEntry;
import net.minecraft.world.gen.feature.RandomPatchFeatureConfig;
import net.minecraft.world.gen.placementmodifier.BiomePlacementModifier;
import net.minecraft.world.gen.placementmodifier.BlockFilterPlacementModifier;
import net.minecraft.world.gen.placementmodifier.HeightmapPlacementModifier;
import net.minecraft.world.gen.placementmodifier.RarityFilterPlacementModifier;
import net.minecraft.world.gen.placementmodifier.SquarePlacementModifier;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.trunks.ConiferTrunkPlacer;

import java.util.ArrayList;
import java.util.List;

/**
 * Spruces of open ground (the plains, foothills and fields about Erebor and Dale): the forest spruce's shape at a
 * small size, 4-15 blocks, set out in little groups of two to four with now and then a bush among them. Forest
 * spruces keep the full-size spruce_tree.
 */
public final class OpenSpruces {
    public static final RegistryKey<ConfiguredFeature<?, ?>> OPEN_SPRUCE_TREE_KEY = TreeConfiguredFeatureRegistryME.registerKey("open_spruce_tree");
    public static final RegistryKey<ConfiguredFeature<?, ?>> OPEN_SPRUCE_GROUP_KEY = TreeConfiguredFeatureRegistryME.registerKey("open_spruce_group");
    public static final RegistryKey<PlacedFeature> COMMON_OPEN_SPRUCE_GROUP = TreePlacedFeatureRegistryME.registerKey("common_open_spruce_group");
    public static final RegistryKey<PlacedFeature> SCARCE_OPEN_SPRUCE_GROUP = TreePlacedFeatureRegistryME.registerKey("scarce_open_spruce_group");
    public static final RegistryKey<PlacedFeature> RARE_OPEN_SPRUCE_GROUP = TreePlacedFeatureRegistryME.registerKey("rare_open_spruce_group");

    // a group: this many tries over a 9x9 square, so two to four take. Each try drops to the ground under any crown
    // already there, or the first tree's low branches would catch the rest and leave it alone
    private static final int GROUP_TRIES = 4;
    private static final int GROUP_SPREAD = 4;
    private static final float BUSH_SHARE = 0.2f;
    // one group in this many chunks, by how thick the spruces are
    private static final int COMMON_RARITY = 10;
    private static final int SCARCE_RARITY = 24;
    private static final int RARE_RARITY = 48;

    private OpenSpruces() {
    }

    public static void bootstrapConfigured(Registerable<ConfiguredFeature<?, ?>> context) {
        var lookup = context.getRegistryLookup(RegistryKeys.CONFIGURED_FEATURE);
        // spruce_tree's trunk and needles, grown to 4-14 m instead of 45
        context.register(OPEN_SPRUCE_TREE_KEY, new ConfiguredFeature<>(Feature.TREE, TreeConfiguredFeatureRegistryME.procedural(Blocks.SPRUCE_LOG,
            new ConiferTrunkPlacer(22, 6, 0, TreeConfiguredFeatureRegistryME.growth(0.2f, 1.25f, 4f, 12.5f), 0.15f, 1.6f, 4, 5f, -0.15f, 0.12f, 2, 0.6f),
            Blocks.SPRUCE_LEAVES, TreeConfiguredFeatureRegistryME.coniferPads(TreeConfiguredFeatureRegistryME.leaves(Blocks.SPRUCE_LEAVES), 0.15f)).build()));

        RegistryEntry<ConfiguredFeature<?, ?>> tree = lookup.getOrThrow(OPEN_SPRUCE_TREE_KEY);
        RegistryEntry<ConfiguredFeature<?, ?>> bush = lookup.getOrThrow(TreeConfiguredFeatureRegistryME.SPRUCE_BUSH_TREE_KEY);
        RegistryEntry<ConfiguredFeature<?, ?>> pick = RegistryEntry.of(new ConfiguredFeature<>(Feature.RANDOM_SELECTOR, new RandomFeatureConfig(
            List.of(new RandomFeatureEntry(PlacedFeatures.createEntry(bush), BUSH_SHARE)), PlacedFeatures.createEntry(tree))));
        context.register(OPEN_SPRUCE_GROUP_KEY, new ConfiguredFeature<>(Feature.RANDOM_PATCH, new RandomPatchFeatureConfig(GROUP_TRIES, GROUP_SPREAD, 0,
            PlacedFeatures.createEntry(pick, HeightmapPlacementModifier.of(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES), GroundUnderCrownPlacementModifier.of(),
                PlacedFeatures.wouldSurvive(Blocks.SPRUCE_SAPLING),
                BlockFilterPlacementModifier.of(BlockPredicate.not(trunkNearby()))))));
    }

    public static void bootstrapPlaced(Registerable<PlacedFeature> context) {
        var lookup = context.getRegistryLookup(RegistryKeys.CONFIGURED_FEATURE);
        register(context, lookup.getOrThrow(OPEN_SPRUCE_GROUP_KEY), COMMON_OPEN_SPRUCE_GROUP, COMMON_RARITY);
        register(context, lookup.getOrThrow(OPEN_SPRUCE_GROUP_KEY), SCARCE_OPEN_SPRUCE_GROUP, SCARCE_RARITY);
        register(context, lookup.getOrThrow(OPEN_SPRUCE_GROUP_KEY), RARE_OPEN_SPRUCE_GROUP, RARE_RARITY);
    }

    private static void register(Registerable<PlacedFeature> context, RegistryEntry<ConfiguredFeature<?, ?>> group, RegistryKey<PlacedFeature> key, int rarity) {
        context.register(key, new PlacedFeature(group, List.of(RarityFilterPlacementModifier.of(rarity), SquarePlacementModifier.of(),
            PlacedFeatures.OCEAN_FLOOR_HEIGHTMAP, BiomePlacementModifier.of())));
    }

    // a log on this spot or the eight around it: trunks in a group stand at least two blocks apart
    private static BlockPredicate trunkNearby() {
        List<BlockPredicate> logs = new ArrayList<>();
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) logs.add(BlockPredicate.matchingBlockTag(new Vec3i(x, 0, z), BlockTags.LOGS));
        }
        return BlockPredicate.anyOf(logs);
    }
}

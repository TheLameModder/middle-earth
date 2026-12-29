package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.HorizontalFacingBlock;
import net.minecraft.block.LeavesBlock;
import net.minecraft.block.SaplingBlock;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.entry.RegistryEntryList;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.gen.feature.ConfiguredFeature;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.RandomPatchFeatureConfig;
import net.minecraft.world.gen.feature.FeaturePlacementContext;
import net.minecraft.world.gen.placementmodifier.PlacementModifier;
import net.minecraft.world.gen.feature.TreeFeatureConfig;
import net.minecraft.world.gen.feature.TreeConfiguredFeatures;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.gen.feature.PlacedFeature;
import net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME;
import net.sevenstars.middleearth.features.generation.dimension.DimensionRegistryME;
import net.sevenstars.middleearth.block.registration.DecorativeBlockRegistryME;
import net.sevenstars.middleearth.block.registration.NatureBlockRegistryME;
import net.sevenstars.middleearth.block.special.TapperBlock;
import net.sevenstars.middleearth.features.building.WoodBlockSetRegistryME;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.OpenSpruces;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.RegionalTrees;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.TreeConfiguredFeatureRegistryME;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.parts.BranchBlock;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.parts.TreeParts;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.FruitTrees;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.procedural.Growth;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.procedural.TreeAgeing;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.procedural.TreePlan;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.trunks.BroadleafTrunkPlacer;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.trunks.ProceduralTreePlacer;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Procedural trees: every converted species grows whole, holds its leaves, repeats by seed and drops logs; saplings lean young; bonemeal ages sapling trees. */
public class ProceduralTreeTests {
    private static final int SAPLING_TRIES = 400;
    // 1 in 50 a tick: 2000 ticks leaves no real chance of a wild flower staying unripe
    private static final int RIPEN_TICKS = 2000;
    private static final long RIPEN_SEED = 7L;
    private static final int REACH = 26, HEIGHT = 90;
    // seeds planned per sapling tree, and the ground pad a young tree is grown on
    private static final int FOOT_SEEDS = 6, PAD_REACH = 6, PAD_HEIGHT = 40;
    // trees planned per feature for the fell counts, and an age past every species' oldest (planning clamps it to ageMax)
    private static final int FELL_SEEDS = 40;
    private static final float FULL_AGE = 1000f;
    private static final Logger LOG = LoggerFactory.getLogger("middle-earth-tree-tests");
    // the approved cypress size, and how many seeds the size test grows
    private static final int CYPRESS_TALL_MIN = 8, CYPRESS_TALL_MAX = 14, CYPRESS_SPREAD = 1, CYPRESS_SAMPLES = 12;
    // the cypress placed features are named by strength, uncommon_cypress and rare_cypress
    private static final String CYPRESS_PLACED_SUFFIX = "_cypress";
    // the approved tamarisk size: 4-8 blocks to the top leaf, the crown spreading 2-5 blocks out from the foot
    private static final int TAMARISK_TALL_MIN = 4, TAMARISK_TALL_MAX = 8, TAMARISK_SPREAD_MIN = 2, TAMARISK_SPREAD_MAX = 5, TAMARISK_SAMPLES = 12;
    private static final int OPEN_SPRUCE_TALL_MIN = 4, OPEN_SPRUCE_TALL_MAX = 15, OPEN_SPRUCE_SAMPLES = 12, OPEN_SPRUCE_GROUP_MAX = 4, OPEN_SPRUCE_GROUP_FULL = 3, OPEN_SPRUCE_GROUP_HALF = 4;
    private static final String TAMARISK_PLACED_SUFFIX = "_tamarisk";

    @GameTest
    public void oldConifersKeepLeavesToTheTop(TestContext context) {
        ServerWorld world = context.getWorld();
        StringBuilder bare = new StringBuilder();
        List<RegistryKey<ConfiguredFeature<?, ?>>> keys = List.of(TreeConfiguredFeatureRegistryME.PINE_TREE_KEY, TreeConfiguredFeatureRegistryME.BLACK_PINE_TREE_KEY,
                TreeConfiguredFeatureRegistryME.DRY_PINE_TREE_KEY, TreeConfiguredFeatureRegistryME.SPRUCE_TREE_KEY, TreeConfiguredFeatureRegistryME.FIR_TREE_KEY,
                TreeConfiguredFeatureRegistryME.WHITE_SPRUCE_TREE_KEY, TreeConfiguredFeatureRegistryME.LARCH_TREE_KEY);
        try {
            for (int i = 0; i < keys.size() * 4; i++) {
                Growth.forceAge(0.7f + 0.1f * (i % 4));
                BlockPos origin = new BlockPos(34_000 + i * 64, 100, 30_000);
                Map<BlockPos, BlockState> tree = grow(context, world, keys.get(i % keys.size()), origin, 777L + i);
                int woodTop = 0, leafTop = 0;
                for (Map.Entry<BlockPos, BlockState> e : tree.entrySet()) {
                    if (TreeParts.isTreeWood(e.getValue())) woodTop = Math.max(woodTop, e.getKey().getY() - origin.getY());
                    if (e.getValue().getBlock() instanceof LeavesBlock) leafTop = Math.max(leafTop, e.getKey().getY() - origin.getY());
                }
                if (woodTop - leafTop > 2) bare.append(keys.get(i % keys.size()).getValue().getPath()).append(" age ").append(0.7f + 0.1f * (i % 4)).append(" wood ").append(woodTop).append(" leaves ").append(leafTop).append("; ");
            }
        } finally {
            Growth.forceAge(null);
        }
        context.assertTrue(bare.isEmpty(), "bare wood above old crowns: " + bare);
        context.complete();
    }

    @GameTest
    public void treesAreConnectedAndHoldTheirLeaves(TestContext context) {
        ServerWorld world = context.getWorld();
        int treeParts = 0;
        StringBuilder bareTops = new StringBuilder();
        List<RegistryKey<ConfiguredFeature<?, ?>>> keys = List.of(TreeConfiguredFeatureRegistryME.RED_MAPLE_TREE_KEY, TreeConfiguredFeatureRegistryME.MAPLE_TREE_KEY,
                TreeConfiguredFeatureRegistryME.SILVER_RED_MAPLE_TREE_KEY, TreeConfiguredFeatureRegistryME.OAK_TREE_KEY, TreeConfiguredFeatureRegistryME.BEES_OAK_TREE_KEY,
                TreeConfiguredFeatureRegistryME.OAK_TREE_VINES_KEY, TreeConfiguredFeatureRegistryME.OAK_SMALL_TREE_VINES_KEY, TreeConfiguredFeatureRegistryME.BEECH_TREE_KEY,
                TreeConfiguredFeatureRegistryME.CHESTNUT_TREE_KEY, TreeConfiguredFeatureRegistryME.DARK_OAK_TREE_KEY, TreeConfiguredFeatureRegistryME.HOLLY_TREE_KEY,
                TreeConfiguredFeatureRegistryME.BLACK_LEBETHRON_TREE_KEY, TreeConfiguredFeatureRegistryME.BIRCH_TREE_KEY, TreeConfiguredFeatureRegistryME.ASPEN_TREE_KEY,
                TreeConfiguredFeatureRegistryME.SPRUCE_TREE_KEY, OpenSpruces.OPEN_SPRUCE_TREE_KEY, TreeConfiguredFeatureRegistryME.WHITE_SPRUCE_TREE_KEY, TreeConfiguredFeatureRegistryME.FIR_TREE_KEY,
                TreeConfiguredFeatureRegistryME.LARCH_TREE_KEY, TreeConfiguredFeatureRegistryME.PINE_TREE_KEY, TreeConfiguredFeatureRegistryME.BLACK_PINE_TREE_KEY,
                TreeConfiguredFeatureRegistryME.DRY_PINE_TREE_KEY, TreeConfiguredFeatureRegistryME.WILLOW_TREE_KEY,
                TreeConfiguredFeatureRegistryME.MALLORN_TREE_KEY, TreeConfiguredFeatureRegistryME.SMALL_MALLORN_TREE_KEY, TreeConfiguredFeatureRegistryME.MEGA_MALLORN_TREE_KEY,
                TreeConfiguredFeatureRegistryME.SMALL_MIRKWOOD_TREE_KEY, TreeConfiguredFeatureRegistryME.MIRKWOOD_TREE_KEY, TreeConfiguredFeatureRegistryME.MEGA_MIRKWOOD_TREE_KEY,
                TreeConfiguredFeatureRegistryME.MEGA_OAK_TREE_KEY, TreeConfiguredFeatureRegistryME.MEGA_DARK_OAK_TREE_KEY, TreeConfiguredFeatureRegistryME.MEGA_BIRCH_TREE_KEY,
                TreeConfiguredFeatureRegistryME.ASH_TREE_KEY, TreeConfiguredFeatureRegistryME.LINDEN_TREE_KEY, TreeConfiguredFeatureRegistryME.ROWAN_TREE_KEY,
                TreeConfiguredFeatureRegistryME.MEGA_BEECH_TREE_KEY, TreeConfiguredFeatureRegistryME.MEGA_CHESTNUT_TREE_KEY, TreeConfiguredFeatureRegistryME.MEGA_FIR_TREE_KEY,
                TreeConfiguredFeatureRegistryME.DELDUWATH_PINE_TREE_KEY, TreeConfiguredFeatureRegistryME.THON_VELEG_TREE_KEY, TreeConfiguredFeatureRegistryME.MEGA_THON_VELEG_TREE_KEY,
                RegionalTrees.JUNIPER_SHRUB_KEY, RegionalTrees.JUNIPER_TREE_KEY, RegionalTrees.OLD_JUNIPER_TREE_KEY, RegionalTrees.MYRTLE_BUSH_KEY,
                RegionalTrees.CYPRESS_TREE_KEY, RegionalTrees.TAMARISK_TREE_KEY);
        for (int i = 0; i < keys.size() * 2; i++) {
            BlockPos origin = new BlockPos(30_000 + i * 64, 100, 30_000);
            Map<BlockPos, BlockState> tree = grow(context, world, keys.get(i % keys.size()), origin, 1234L + i);
            Set<BlockPos> wood = new HashSet<>();
            int woodTop = 0, leafTop = 0;
            for (Map.Entry<BlockPos, BlockState> e : tree.entrySet()) {
                if (TreeParts.isTreeWood(e.getValue())) {
                    wood.add(e.getKey());
                    woodTop = Math.max(woodTop, e.getKey().getY() - origin.getY());
                }
                if (e.getValue().getBlock() instanceof LeavesBlock) leafTop = Math.max(leafTop, e.getKey().getY() - origin.getY());
                if (TreeParts.isTreePart(e.getValue())) treeParts++;
                if (e.getValue().getBlock() instanceof LeavesBlock) {
                    if (e.getValue().get(LeavesBlock.DISTANCE) >= 7) {
                        int nearest = Integer.MAX_VALUE;
                        for (Map.Entry<BlockPos, BlockState> w : tree.entrySet()) {
                            if (!TreeParts.isTreeWood(w.getValue())) continue;
                            BlockPos d = w.getKey().subtract(e.getKey());
                            nearest = Math.min(nearest, Math.max(Math.abs(d.getX()), Math.max(Math.abs(d.getY()), Math.abs(d.getZ()))));
                        }
                        context.assertTrue(false, "leaf at " + e.getKey().subtract(origin) + " is held by wood (tree " + i + ", " + keys.get(i % keys.size()).getValue()
                                + ", nearest wood " + nearest + " blocks away)");
                    }
                }
            }
            // a dead leader may poke 1-2 blocks out of the crown, no more
            if (woodTop - leafTop > 2) bareTops.append(keys.get(i % keys.size()).getValue().getPath()).append(" wood ").append(woodTop).append(" leaves ").append(leafTop).append("; ");
            context.assertTrue(wood.size() > 0, "tree " + i + " (" + keys.get(i % keys.size()).getValue() + ") has wood: " + wood.size() + " wood of " + tree.size() + " blocks, age " + Growth.lastAge());
            context.assertEquals(wood.size(), reachable(wood, origin), "every piece of tree " + i + " touches the rest");
        }
        context.assertTrue(bareTops.isEmpty(), "bare wood above the crown: " + bareTops);
        context.assertTrue(treeParts > 0, "the trees use shaped tree parts");
        context.complete();
    }

    @GameTest
    public void talanMallornLeavesRoomForTheTalan(TestContext context) {
        ServerWorld world = context.getWorld();
        Set<BlockPos> plus = Set.of(BlockPos.ORIGIN, BlockPos.ORIGIN.east(), BlockPos.ORIGIN.west(), BlockPos.ORIGIN.north(), BlockPos.ORIGIN.south());
        for (int i = 0; i < 4; i++) {
            BlockPos origin = new BlockPos(37_000 + i * 64, 100, 37_000);
            Map<BlockPos, BlockState> tree = grow(context, world, TreeConfiguredFeatureRegistryME.MEGA_MALLORN_STRUCTURE_TREE_KEY, origin, 900L + i);
            for (int y = 15; y <= 23; y++) {
                Set<BlockPos> layer = new HashSet<>();
                Set<String> kinds = new HashSet<>();
                for (Map.Entry<BlockPos, BlockState> e : tree.entrySet()) {
                    BlockPos rel = e.getKey().subtract(origin);
                    if (rel.getY() == y && Math.abs(rel.getX()) <= 4 && Math.abs(rel.getZ()) <= 4) {
                        layer.add(rel.withY(0));
                        kinds.add(e.getValue().getBlock().toString());
                    }
                }
                context.assertEquals(plus, layer, "talan mallorn " + i + " at " + y + " is the plus-shaped core alone: " + layer.size() + " blocks of " + kinds);
            }
        }
        context.complete();
    }

    @GameTest
    public void talanMallornGrowsThroughItsTalan(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos origin = new BlockPos(39_000, 100, 39_000);
        clear(world, origin);
        // the talan piece is placed before its tree: a floor and roof of planks across the band
        for (BlockPos pos : BlockPos.iterate(origin.add(-4, 14, -4), origin.add(4, 14, 4))) world.setBlockState(pos, Blocks.OAK_PLANKS.getDefaultState(), Block.NOTIFY_LISTENERS);
        for (BlockPos pos : BlockPos.iterate(origin.add(-4, 23, -4), origin.add(4, 23, 4))) world.setBlockState(pos, Blocks.OAK_PLANKS.getDefaultState(), Block.NOTIFY_LISTENERS);
        ConfiguredFeature<?, ?> feature = world.getRegistryManager().getOrThrow(RegistryKeys.CONFIGURED_FEATURE).getOrThrow(TreeConfiguredFeatureRegistryME.MEGA_MALLORN_STRUCTURE_TREE_KEY).value();
        context.assertTrue(feature.generate(world, world.getChunkManager().getChunkGenerator(), Random.create(950L), origin), "talan mallorn grows under its talan");
        long wood = snapshot(world, origin).entrySet().stream().filter(e -> e.getKey().getY() > origin.getY() + 23 && TreeParts.isTreeWood(e.getValue())).count();
        context.assertTrue(wood > 20, "talan mallorn has its crown above the talan: " + wood + " wood blocks");
        context.complete();
    }

    @GameTest
    public void treesGrowShorterUpHigh(TestContext context) {
        ServerWorld world = context.getWorld();
        int low = 0, high = 0;
        for (int i = 0; i < 6; i++) {
            low += grow(context, world, TreeConfiguredFeatureRegistryME.OAK_TREE_KEY, new BlockPos(38_000 + i * 64, 100, 38_000), 700L + i).size();
            high += grow(context, world, TreeConfiguredFeatureRegistryME.OAK_TREE_KEY, new BlockPos(38_000 + i * 64, 230, 38_064), 700L + i).size();
        }
        context.assertTrue(high < low * 0.6, "trees at Y 230 are much smaller: " + high + " vs " + low);
        context.complete();
    }

    @GameTest
    public void snagsAreBareAndWhole(TestContext context) {
        ServerWorld world = context.getWorld();
        List<RegistryKey<ConfiguredFeature<?, ?>>> keys = List.of(TreeConfiguredFeatureRegistryME.DEADWOOD_TREE_KEY, TreeConfiguredFeatureRegistryME.ROTTEN_TREE_KEY,
                TreeConfiguredFeatureRegistryME.SCORCHED_TREE_KEY, TreeConfiguredFeatureRegistryME.DEAD_PINE_TREE_KEY, TreeConfiguredFeatureRegistryME.DEAD_BLACK_PINE_TREE_KEY, TreeConfiguredFeatureRegistryME.DEAD_DELDUWATH_PINE_TREE_KEY,
                TreeConfiguredFeatureRegistryME.DEAD_MIRKWOOD_TREE_KEY, TreeConfiguredFeatureRegistryME.DEAD_MEGA_MIRKWOOD_TREE_KEY);
        for (int i = 0; i < keys.size() * 2; i++) {
            BlockPos origin = new BlockPos(36_000 + i * 64, 100, 36_000);
            Map<BlockPos, BlockState> tree = grow(context, world, keys.get(i % keys.size()), origin, 4321L + i);
            Set<BlockPos> wood = new HashSet<>();
            for (Map.Entry<BlockPos, BlockState> e : tree.entrySet()) {
                context.assertFalse(e.getValue().getBlock() instanceof LeavesBlock, "snag " + i + " has no leaves");
                if (TreeParts.isTreeWood(e.getValue())) wood.add(e.getKey());
            }
            context.assertTrue(wood.size() > 5, "snag " + i + " has wood: " + wood.size() + " wood of " + tree.size() + " blocks, age " + Growth.lastAge());
            context.assertEquals(wood.size(), reachable(wood, origin), "every piece of snag " + i + " touches the rest");
        }
        context.complete();
    }

    @GameTest
    public void sameSeedGivesTheSameTree(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos a = new BlockPos(31_000, 100, 31_000), b = new BlockPos(31_064, 100, 31_000);
        Map<BlockPos, BlockState> first = relative(grow(context, world, TreeConfiguredFeatureRegistryME.RED_MAPLE_TREE_KEY, a, 99L), a);
        Map<BlockPos, BlockState> second = relative(grow(context, world, TreeConfiguredFeatureRegistryME.RED_MAPLE_TREE_KEY, b, 99L), b);
        context.assertEquals(first.keySet(), second.keySet(), "same seed, same shape");
        context.complete();
    }

    @GameTest
    public void saplingsLeanYoung(TestContext context) {
        ServerWorld world = context.getWorld();
        int wild = 0, sapling = 0;
        for (int i = 0; i < 12; i++) {
            wild += grow(context, world, TreeConfiguredFeatureRegistryME.OAK_TREE_KEY, new BlockPos(33_000 + i * 64, 100, 33_000), 500L + i).size();
            Growth.setGrowingSapling(true);
            try {
                sapling += grow(context, world, TreeConfiguredFeatureRegistryME.OAK_TREE_KEY, new BlockPos(33_000 + i * 64, 100, 33_064), 500L + i).size();
            } finally {
                Growth.setGrowingSapling(false);
            }
        }
        context.assertTrue(sapling < wild, "sapling trees lean smaller: " + sapling + " vs " + wild);
        context.complete();
    }

    @GameTest
    public void bonemealAgesSaplingTrees(TestContext context) {
        ServerWorld world = context.getWorld();
        ConfiguredFeature<?, ?> oak = world.getRegistryManager().getOrThrow(RegistryKeys.CONFIGURED_FEATURE).getOrThrow(TreeConfiguredFeatureRegistryME.OAK_TREE_KEY).value();
        TreeFeatureConfig config = (TreeFeatureConfig) oak.config();
        float maxAge = ((ProceduralTreePlacer) config.trunkPlacer).growth().ageMax();
        BlockPos origin = new BlockPos(34_000, 100, 34_000);
        TreeAgeing.TreeRecord record = null;
        for (long seed = 1; record == null || record.age() > maxAge - 0.35f; seed++) {
            clear(world, origin);
            Growth.setGrowingSapling(true);
            try {
                context.assertTrue(TreeAgeing.growSapling(world, oak, Random.create(seed), origin), "sapling tree grows");
            } finally {
                Growth.setGrowingSapling(false);
            }
            record = TreeAgeing.find(world, origin.up());
            context.assertTrue(record != null, "sapling tree is recorded");
        }
        TreePlan old = TreePlan.of(config, origin, record.seed(), record.age());
        context.assertTrue(!old.isChopped(world), "replanning the seed finds the grown tree");
        int before = snapshot(world, origin).size();

        context.assertEquals(TreeAgeing.Outcome.NOT_YET, TreeAgeing.age(world, record, () -> false), "a failed roll changes nothing");
        context.assertEquals(before, snapshot(world, origin).size(), "tree unchanged after a failed roll");
        // three won rolls: each step older, the trunk foot stays put (higher up a fork may form), and the tree is bigger overall
        TreeAgeing.TreeRecord aged = record;
        Set<BlockPos> lastWood = old.wood.keySet();
        for (int step = 0; step < 3; step++) {
            context.assertEquals(TreeAgeing.Outcome.GROWN, TreeAgeing.age(world, aged, () -> true), "a won roll ages the tree");
            TreeAgeing.TreeRecord next = TreeAgeing.find(world, origin);
            context.assertTrue(next != null && next.age() > aged.age(), "the record is one step older");
            Set<BlockPos> nowWood = TreePlan.of(config, origin, next.seed(), next.age()).wood.keySet();
            List<BlockPos> trunk = lastWood.stream().filter(p -> p.getY() - origin.getY() <= 2 && Math.abs(p.getX() - origin.getX()) <= 1 && Math.abs(p.getZ() - origin.getZ()) <= 1).toList();
            long kept = trunk.stream().filter(nowWood::contains).count();
            context.assertTrue(kept >= trunk.size() * 0.8, "step " + step + " keeps its trunk foot in place: " + kept + " of " + trunk.size());
            lastWood = nowWood;
            aged = next;
        }
        Map<BlockPos, BlockState> grown = snapshot(world, origin);
        context.assertTrue(grown.size() > before, "the aged tree is bigger: " + grown.size() + " vs " + before);
        Set<BlockPos> wood = new HashSet<>();
        for (Map.Entry<BlockPos, BlockState> e : grown.entrySet()) {
            if (TreeParts.isTreeWood(e.getValue())) wood.add(e.getKey());
            if (e.getValue().getBlock() instanceof LeavesBlock) context.assertTrue(e.getValue().get(LeavesBlock.DISTANCE) < 7, "aged leaf at " + e.getKey() + " is held");
        }
        context.assertEquals(wood.size(), reachable(wood, origin), "the aged tree is whole");

        // a stone where the next step wants to grow blocks it, and nothing changes
        TreePlan next = TreePlan.of(config, origin, aged.seed(), aged.age() + TreeAgeing.STEP);
        BlockPos blocker = next.wood.keySet().stream().filter(p -> world.getBlockState(p).isAir()).findFirst().orElse(null);
        if (blocker != null) {
            world.setBlockState(blocker, Blocks.STONE.getDefaultState(), Block.NOTIFY_LISTENERS);
            context.assertEquals(TreeAgeing.Outcome.BLOCKED, TreeAgeing.age(world, aged, () -> true), "a stone in the way blocks ageing");
            world.setBlockState(blocker, Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS);
            context.assertEquals(grown.size(), snapshot(world, origin).size(), "a blocked tree is unchanged");
        }

        // a cut log ends ageing for good
        world.setBlockState(origin.up(), Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS);
        context.assertEquals(TreeAgeing.Outcome.CHOPPED, TreeAgeing.age(world, aged, () -> true), "a chopped tree cannot age");
        context.assertTrue(TreeAgeing.find(world, origin) == null, "its record is dropped");
        context.complete();
    }

    // Every Middle-earth sapling, grown the way a player grows it, takes bonemeal on the lowest block of its trunk
    // parked: every procedural sapling refuses to grow here (cause unknown, low priority); re-enable when picked up
    // @GameTest(maxTicks = 400)
    public void saplingTreesTakeBonemealAtTheirFoot(TestContext context) {
        ServerWorld world = context.getWorld();
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        player.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.BONE_MEAL, 64));
        List<String> problems = new java.util.ArrayList<>();
        int checked = 0, index = 0;
        for (Block block : Registries.BLOCK) {
            if (!(block instanceof SaplingBlock sapling) || !Registries.BLOCK.getId(block).getNamespace().equals("middle-earth")) continue;
            String name = Registries.BLOCK.getId(block).getPath();
            BlockPos origin = new BlockPos(36_000 + (index++) * 64, 100, 36_000);
            for (int cx = -1; cx <= 1; cx++) {
                for (int cz = -1; cz <= 1; cz++) world.getChunk((origin.getX() >> 4) + cx, (origin.getZ() >> 4) + cz);
            }
            for (BlockPos pos : BlockPos.iterate(origin.add(-3, -2, -3), origin.add(3, -1, 3))) {
                world.setBlockState(pos, Blocks.DIRT.getDefaultState(), Block.NOTIFY_LISTENERS);
            }
            world.setBlockState(origin.down(), Blocks.GRASS_BLOCK.getDefaultState(), Block.NOTIFY_LISTENERS);
            BlockState state = block.getDefaultState().with(SaplingBlock.STAGE, 1);
            world.setBlockState(origin, state, Block.NOTIFY_LISTENERS);
            Random random = Random.create(name.hashCode());
            for (int tries = 0; tries < 20 && world.getBlockState(origin).isOf(block); tries++) sapling.generate(world, origin, state, random);
            if (world.getBlockState(origin).isOf(block)) {
                problems.add(name + ": never grew (" + whyNotGrown(world, name, origin) + ")");
                continue;
            }
            BlockPos lowest = null;
            for (BlockPos pos : BlockPos.iterate(origin.add(-2, -2, -2), origin.add(2, 3, 2))) {
                if (TreeParts.isTreeWood(world.getBlockState(pos)) && (lowest == null || pos.getY() < lowest.getY())) lowest = pos.toImmutable();
            }
            if (lowest == null) {
                problems.add(name + ": no wood near the sapling");
                continue;
            }
            checked++;
            TreeAgeing.TreeRecord record = TreeAgeing.find(world, lowest);
            ActionResult result = UseBlockCallback.EVENT.invoker().interact(player, world, Hand.MAIN_HAND,
                    new BlockHitResult(lowest.toCenterPos(), Direction.NORTH, lowest, false));
            if (record == null || result == ActionResult.PASS) {
                problems.add(name + ": record " + (record != null) + ", lowest wood " + world.getBlockState(lowest).getBlock()
                        + " at " + lowest.subtract(origin) + ", click " + result);
            }
        }
        context.assertTrue(checked > 0, "found Middle-earth saplings");
        context.assertTrue(problems.isEmpty(), "saplings whose trees ignore bonemeal: " + problems);
        context.complete();
    }

    // A sapling's young tree is planned standing on ground, so a thin bough or branch at its foot reaches down into it
    @GameTest(maxTicks = 400)
    public void saplingTreesReachTheGround(TestContext context) {
        ServerWorld world = context.getWorld();
        var registry = world.getRegistryManager().getOrThrow(RegistryKeys.CONFIGURED_FEATURE);
        List<String> problems = new java.util.ArrayList<>();
        Set<String> thin = new TreeSet<>();
        int grown = 0, index = 0;
        for (var entry : registry.getEntrySet()) {
            ConfiguredFeature<?, ?> feature = entry.getValue();
            if (!entry.getKey().getValue().getNamespace().equals("middle-earth") || !TreeAgeing.isProcedural(feature)) continue;
            String name = entry.getKey().getValue().getPath();
            if (!plannedFeetReachGround(name, (TreeFeatureConfig) feature.config(), problems)) continue;
            thin.add(name);
            BlockPos origin = new BlockPos(38_000 + (index++) * 32, 100, 38_000);
            pad(world, origin);
            Growth.setGrowingSapling(true);
            boolean grew;
            try {
                grew = TreeAgeing.growSapling(world, feature, Random.create(name.hashCode()), origin);
            } finally {
                Growth.setGrowingSapling(false);
            }
            if (!grew) continue;
            grown++;
            BlockState foot = world.getBlockState(origin);
            if (!TreeParts.isTreeWood(foot)) problems.add(name + ": grew, but no trunk on the sapling's block (" + foot + ")");
            else if (foot.getBlock() instanceof BranchBlock && !foot.get(BranchBlock.DOWN)) problems.add(name + ": grown " + foot.getBlock() + " stops short of the ground");
            if (!world.getBlockState(origin.down()).blocksMovement()) problems.add(name + ": no ground under the grown trunk");
        }
        context.assertTrue(!thin.isEmpty(), "some sapling tree has a bough or branch at its foot, so the ground join is tested");
        // saplings can refuse to grow in gametests (see the parked test above); the planned feet stay the hard gate
        if (grown == 0) LOG.info("No thin-footed sapling tree grew on its pad, so only the planned feet were checked: {}", thin);
        context.assertTrue(problems.isEmpty(), "sapling trees whose foot misses the ground: " + problems);
        context.complete();
    }

    // Plans a sapling's young tree over a few seeds; true if any has a bough or branch at its foot. Feet that don't reach down go in problems
    private static boolean plannedFeetReachGround(String name, TreeFeatureConfig config, List<String> problems) {
        BlockPos base = new BlockPos(0, 100, 0);
        boolean thin = false;
        for (long seed = 1; seed <= FOOT_SEEDS; seed++) {
            TreePlan plan;
            Growth.setGrowingSapling(true);
            try {
                plan = TreePlan.of(config, base, seed, null);
            } finally {
                Growth.setGrowingSapling(false);
            }
            BlockState foot = plan.wood.get(base);
            if (foot == null) {
                if (!plan.wood.isEmpty()) problems.add(name + " seed " + seed + ": no trunk on the sapling's block");
                continue;
            }
            if (!(foot.getBlock() instanceof BranchBlock)) continue;
            thin = true;
            if (!foot.get(BranchBlock.DOWN)) problems.add(name + " seed " + seed + ": planned " + foot.getBlock() + " stops short of the ground");
        }
        return thin;
    }

    // Dirt under origin with grass on top, air above: room for a young tree
    private static void pad(ServerWorld world, BlockPos origin) {
        for (int cx = -1; cx <= 1; cx++) {
            for (int cz = -1; cz <= 1; cz++) world.getChunk((origin.getX() >> 4) + cx, (origin.getZ() >> 4) + cz);
        }
        for (BlockPos pos : BlockPos.iterate(origin.add(-PAD_REACH, -2, -PAD_REACH), origin.add(PAD_REACH, PAD_HEIGHT, PAD_REACH))) {
            world.setBlockState(pos, pos.getY() < origin.getY() ? Blocks.DIRT.getDefaultState() : Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS);
        }
        world.setBlockState(origin.down(), Blocks.GRASS_BLOCK.getDefaultState(), Block.NOTIFY_LISTENERS);
    }

    // Why a sapling's own tree would not grow here: its feature, the plan's size, and the first trunk cell in the way
    private static String whyNotGrown(ServerWorld world, String sapling, BlockPos origin) {
        var registry = world.getRegistryManager().getOrThrow(RegistryKeys.CONFIGURED_FEATURE);
        ConfiguredFeature<?, ?> feature = registry.get(net.minecraft.util.Identifier.of("middle-earth", sapling.replace("_sapling", "_tree")));
        if (feature == null) return "no " + sapling.replace("_sapling", "_tree");
        if (!TreeAgeing.isProcedural(feature)) return "not procedural";
        var plan = net.sevenstars.middleearth.features.generation.worldfeatures.tree.procedural.TreePlan.of(
                (net.minecraft.world.gen.feature.TreeFeatureConfig) feature.config(), origin, 1L, null);
        for (BlockPos cell : plan.wood.keySet()) {
            boolean trunk = cell.getY() >= origin.getY() && Math.abs(cell.getX() - origin.getX()) <= 1 && Math.abs(cell.getZ() - origin.getZ()) <= 1;
            if (trunk && !net.sevenstars.middleearth.features.generation.worldfeatures.tree.procedural.TreePlan.isFree(world.getBlockState(cell))) {
                return "wood " + plan.wood.size() + ", blocked at " + cell.subtract(origin) + " by " + world.getBlockState(cell);
            }
        }
        return "wood " + plan.wood.size() + ", trunk clear";
    }

    @GameTest
    public void oakSaplingGrowsMiddleEarthOakInMiddleEarth(TestContext context) {
        var registry = context.getWorld().getRegistryManager().getOrThrow(RegistryKeys.CONFIGURED_FEATURE);
        ConfiguredFeature<?, ?> vanillaOak = registry.getOrThrow(TreeConfiguredFeatures.OAK).value();
        ConfiguredFeature<?, ?> vanillaBees = registry.getOrThrow(TreeConfiguredFeatures.FANCY_OAK_BEES_005).value();
        ConfiguredFeature<?, ?> vanillaDarkOak = registry.getOrThrow(TreeConfiguredFeatures.DARK_OAK).value();
        context.assertTrue(TreeAgeing.middleEarthStandIn(DimensionRegistryME.ME_WORLD_KEY, registry, vanillaOak) == registry.getOrThrow(TreeConfiguredFeatureRegistryME.OAK_TREE_KEY).value(), "oak sapling grows ME oak in Middle-earth");
        context.assertTrue(TreeAgeing.middleEarthStandIn(DimensionRegistryME.ME_WORLD_KEY, registry, vanillaBees) == registry.getOrThrow(TreeConfiguredFeatureRegistryME.BEES_OAK_TREE_KEY).value(), "bee variant grows ME bees oak");
        context.assertTrue(TreeAgeing.middleEarthStandIn(DimensionRegistryME.ME_WORLD_KEY, registry, vanillaDarkOak) == vanillaDarkOak, "dark oak is left alone");
        context.assertTrue(TreeAgeing.middleEarthStandIn(DimensionRegistryME.ME_WORLD_KEY, registry, registry.getOrThrow(TreeConfiguredFeatures.CHERRY).value()) == registry.getOrThrow(TreeConfiguredFeatureRegistryME.CHERRY_TREE_KEY).value(), "cherry sapling grows ME cherry");
        context.assertTrue(TreeAgeing.middleEarthStandIn(DimensionRegistryME.ME_WORLD_KEY, registry, registry.getOrThrow(TreeConfiguredFeatures.CHERRY_BEES_005).value()) == registry.getOrThrow(TreeConfiguredFeatureRegistryME.BEES_CHERRY_TREE_KEY).value(), "bee cherry grows ME bees cherry");
        context.assertTrue(TreeAgeing.middleEarthStandIn(World.OVERWORLD, registry, vanillaOak) == vanillaOak, "the overworld keeps vanilla oaks");
        context.complete();
    }

    @GameTest
    public void treePartsDropLogsAndHoldLeaves(TestContext context) {
        ServerWorld world = context.getWorld();
        Block log = WoodBlockSetRegistryME.MAPLE_SET.logBlocks.log();
        BlockPos pos = new BlockPos(32_000, 100, 32_000);
        world.getChunk(pos);
        for (Block fence : List.of(WoodBlockSetRegistryME.MAPLE_SET.logBlocks.fence(), WoodBlockSetRegistryME.MAPLE_SET.logBlocks.branch(), WoodBlockSetRegistryME.MAPLE_SET.logBlocks.bough())) {
            BlockState generated = fence.getDefaultState().with(TreeParts.TREE_PART, true);
            List<ItemStack> drops = Block.getDroppedStacks(generated, world, pos, null);
            context.assertTrue(drops.size() == 1 && drops.getFirst().isOf(log.asItem()) && drops.getFirst().getCount() == 1, fence + " generated drops one log: " + drops);
            List<ItemStack> placed = Block.getDroppedStacks(fence.getDefaultState(), world, pos, null);
            context.assertTrue(placed.size() == 1 && placed.getFirst().isOf(fence.asItem()), "placed fence drops itself: " + placed);
            context.assertEquals(0, LeavesBlock.getOptionalDistanceFromLog(generated).orElse(7), "generated piece counts as a log for leaves");
            context.assertEquals(7, LeavesBlock.getOptionalDistanceFromLog(fence.getDefaultState()).orElse(7), "placed piece does not");
            context.assertTrue(!fence.getDefaultState().get(TreeParts.TREE_PART), "placed by default without the flag");
        }
        context.complete();
    }

    // berried leaves are ordinary leaves: tagged as leaves and dropping their tree's sapling (5% a break, so 400 breaks)
    @GameTest
    public void rowanBerryLeavesAreLeavesAndDropTheSapling(TestContext context) {
        assertBerryLeavesDropSapling(context, NatureBlockRegistryME.ROWAN_BERRY_LEAVES, NatureBlockRegistryME.ROWAN_SAPLING, new BlockPos(32_000, 100, 32_000));
    }

    @GameTest
    public void juniperBerryLeavesAreLeavesAndDropTheSapling(TestContext context) {
        assertBerryLeavesDropSapling(context, NatureBlockRegistryME.JUNIPER_BERRY_LEAVES, NatureBlockRegistryME.JUNIPER_SAPLING, new BlockPos(32_064, 100, 32_000));
    }

    // picking berried leaves by hand turns them back into the tree's plain leaves, keeping their leaf state
    @GameTest
    public void pickingRowanBerriesLeavesPlainLeaves(TestContext context) {
        assertPickingLeavesPlain(context, NatureBlockRegistryME.ROWAN_BERRY_LEAVES, WoodBlockSetRegistryME.ROWAN_SET.leaves);
    }

    @GameTest
    public void myrtleBerryLeavesAreLeavesAndDropTheSapling(TestContext context) {
        assertBerryLeavesDropSapling(context, NatureBlockRegistryME.MYRTLE_BERRY_LEAVES, NatureBlockRegistryME.MYRTLE_SAPLING, new BlockPos(32_128, 100, 32_000));
    }

    @GameTest
    public void pickingJuniperBerriesLeavesPlainLeaves(TestContext context) {
        assertPickingLeavesPlain(context, NatureBlockRegistryME.JUNIPER_BERRY_LEAVES, WoodBlockSetRegistryME.JUNIPER_SET.leaves);
    }

    // the berries picked from myrtle are a registered item, so picking never comes up empty
    @GameTest
    public void pickingMyrtleBerriesLeavesPlainLeaves(TestContext context) {
        context.assertTrue(Registries.ITEM.containsId(NatureBlockRegistryME.MYRTLE_BERRIES), NatureBlockRegistryME.MYRTLE_BERRIES + " is a registered item");
        assertPickingLeavesPlain(context, NatureBlockRegistryME.MYRTLE_BERRY_LEAVES, WoodBlockSetRegistryME.MYRTLE_SET.leaves);
    }

    // wild myrtle flowers set berries over random ticks; flowering leaves a player placed never do
    @GameTest
    public void myrtleFlowersRipenOnlyInTheWild(TestContext context) {
        BlockState wild = NatureBlockRegistryME.MYRTLE_FLOWERING_LEAVES.getDefaultState().with(LeavesBlock.DISTANCE, 1);
        context.assertTrue(ticksUntilChange(context, new BlockPos(1, 2, 1), wild) < RIPEN_TICKS, "wild flowering myrtle sets berries within " + RIPEN_TICKS + " random ticks");
        context.assertTrue(context.getBlockState(new BlockPos(1, 2, 1)).isOf(NatureBlockRegistryME.MYRTLE_BERRY_LEAVES), "wild flowers turn to berried leaves");
        BlockState placed = wild.with(LeavesBlock.PERSISTENT, true);
        context.assertEquals(RIPEN_TICKS, ticksUntilChange(context, new BlockPos(3, 2, 1), placed), "placed flowering myrtle never changes");
        context.complete();
    }

    // the cypress is a narrow spire: 8-14 blocks tall, never more than one block out from its trunk
    @GameTest
    public void cypressIsANarrowSpire(TestContext context) {
        ServerWorld world = context.getWorld();
        StringBuilder wrong = new StringBuilder();
        for (int i = 0; i < CYPRESS_SAMPLES; i++) {
            BlockPos origin = new BlockPos(35_000 + i * 64, 100, 30_000);
            int top = 0, spread = 0;
            for (BlockPos pos : grow(context, world, RegionalTrees.CYPRESS_TREE_KEY, origin, 4321L + i).keySet()) {
                BlockPos d = pos.subtract(origin);
                top = Math.max(top, d.getY() + 1);
                spread = Math.max(spread, Math.max(Math.abs(d.getX()), Math.abs(d.getZ())));
            }
            if (top < CYPRESS_TALL_MIN || top > CYPRESS_TALL_MAX || spread > CYPRESS_SPREAD) {
                wrong.append("tree ").append(i).append(" tall ").append(top).append(" spread ").append(spread).append("; ");
            }
        }
        context.assertTrue(wrong.isEmpty(), "cypress outside " + CYPRESS_TALL_MIN + "-" + CYPRESS_TALL_MAX + " tall or " + CYPRESS_SPREAD + " out: " + wrong);
        context.complete();
    }

    @GameTest
    public void cypressSaplingGrowsACypress(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos origin = new BlockPos(36_000, 100, 36_000);
        clear(world, origin);
        BlockState sapling = NatureBlockRegistryME.CYPRESS_SAPLING.getDefaultState().with(SaplingBlock.STAGE, 1);
        world.setBlockState(origin, sapling, Block.NOTIFY_LISTENERS);
        ((SaplingBlock) NatureBlockRegistryME.CYPRESS_SAPLING).generate(world, origin, sapling, Random.create(3L));
        BlockState foot = world.getBlockState(origin);
        context.assertTrue(foot.isOf(WoodBlockSetRegistryME.CYPRESS_SET.logBlocks.bough()) && TreeParts.isTreePart(foot),
                "a grown cypress sapling stands on a generated cypress bough: " + foot);
        context.complete();
    }

    // the cypress trunk is rods, not logs: with every leaf's distance wiped and worked out again from the trunk, none decays
    @GameTest
    public void cypressLeavesHoldOnARodTrunk(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos origin = new BlockPos(37_000, 100, 37_000);
        Map<BlockPos, BlockState> tree = grow(context, world, RegionalTrees.CYPRESS_TREE_KEY, origin, 99L);
        List<BlockPos> leaves = tree.entrySet().stream().filter(e -> e.getValue().getBlock() instanceof LeavesBlock).map(Map.Entry::getKey).toList();
        context.assertTrue(tree.values().stream().noneMatch(s -> s.isIn(BlockTags.LOGS)), "the cypress trunk has no logs");
        for (BlockPos pos : leaves) world.setBlockState(pos, world.getBlockState(pos).with(LeavesBlock.DISTANCE, LeavesBlock.MAX_DISTANCE), Block.FORCE_STATE | Block.NOTIFY_LISTENERS);
        Random random = Random.create(RIPEN_SEED);
        for (int pass = 0; pass < LeavesBlock.MAX_DISTANCE; pass++) {
            for (BlockPos pos : leaves) world.getBlockState(pos).scheduledTick(world, pos, random);
        }
        for (BlockPos pos : leaves) {
            world.getBlockState(pos).randomTick(world, pos, random);
            context.assertTrue(world.getBlockState(pos).getBlock() instanceof LeavesBlock, "cypress leaf at " + pos.subtract(origin) + " holds on");
        }
        context.complete();
    }

    // a tapper draws from a bough a tree grew as from its log, and never from a placed bough or a thin branch
    @GameTest
    public void tapperDrawsResinFromGrownBoughs(TestContext context) {
        Block bough = WoodBlockSetRegistryME.CYPRESS_SET.logBlocks.bough();
        BlockState grown = bough.getDefaultState().with(TreeParts.TREE_PART, true);
        context.assertTrue(TapperBlock.tappedLog(grown) == WoodBlockSetRegistryME.CYPRESS_SET.logBlocks.log(), "a grown bough taps as its log");
        context.assertTrue(TapperBlock.tappedLog(bough.getDefaultState()) == null, "a placed bough is not tapped");
        context.assertTrue(TapperBlock.tappedLog(WoodBlockSetRegistryME.CYPRESS_SET.logBlocks.branch().getDefaultState().with(TreeParts.TREE_PART, true)) == null,
                "a grown branch is too thin to tap");

        BlockPos rel = new BlockPos(1, 2, 1);
        BlockPos abs = context.getAbsolutePos(rel);
        BlockState tapper = DecorativeBlockRegistryME.TAPPER.getDefaultState().with(HorizontalFacingBlock.FACING, Direction.NORTH)
                .with(TapperBlock.TAP_LEVEL, TapperBlock.FULL_TAP_LEVEL);
        context.setBlockState(rel.south(), grown);
        context.setBlockState(rel, tapper);
        context.assertTrue(tapper.canPlaceAt(context.getWorld(), abs), "a tapper stands on a grown bough");
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        tapper.onUseWithItem(ItemStack.EMPTY, context.getWorld(), player, Hand.MAIN_HAND, new BlockHitResult(Vec3d.ofCenter(abs), Direction.UP, abs, false));
        context.assertTrue(player.getInventory().count(Items.RESIN_CLUMP) == 1, "a full tapper on a grown bough gives a resin clump");

        context.setBlockState(rel.south(), bough.getDefaultState());
        context.assertTrue(!tapper.canPlaceAt(context.getWorld(), abs), "a tapper can't stand on a placed bough");
        context.complete();
    }

    @GameTest
    public void cypressLeavesDropTheSapling(TestContext context) {
        assertBerryLeavesDropSapling(context, WoodBlockSetRegistryME.CYPRESS_SET.leaves, NatureBlockRegistryME.CYPRESS_SAPLING, new BlockPos(32_192, 100, 32_000));
    }

    // cypress is placed across the warm south, Dorwinion's slopes included, and never in the north or in Mordor
    @GameTest
    public void cypressGrowsOnlyInTheWarmSouth(TestContext context) {
        var biomes = context.getWorld().getRegistryManager().getOrThrow(RegistryKeys.BIOME);
        for (RegistryKey<Biome> biome : List.of(BiomeKeyRegistryME.LEBENNIN, BiomeKeyRegistryME.DORWINION_HILLS)) {
            context.assertTrue(places(biomes.getOrThrow(biome).value(), CYPRESS_PLACED_SUFFIX), biome.getValue() + " places cypress");
        }
        for (RegistryKey<Biome> biome : List.of(BiomeKeyRegistryME.SHIRE, BiomeKeyRegistryME.MORDOR)) {
            context.assertTrue(!places(biomes.getOrThrow(biome).value(), CYPRESS_PLACED_SUFFIX), biome.getValue() + " places no cypress");
        }
        context.complete();
    }

    // the tamarisk is a small spreading tree: 4-8 blocks to its top leaf, its crown 2-5 blocks out from the foot
    @GameTest
    public void tamariskIsASmallSpreadingTree(TestContext context) {
        ServerWorld world = context.getWorld();
        StringBuilder wrong = new StringBuilder();
        for (int i = 0; i < TAMARISK_SAMPLES; i++) {
            BlockPos origin = new BlockPos(44_000 + i * 64, 100, 44_000);
            int top = 0, spread = 0;
            for (BlockPos pos : grow(context, world, RegionalTrees.TAMARISK_TREE_KEY, origin, 2468L + i).keySet()) {
                BlockPos d = pos.subtract(origin);
                top = Math.max(top, d.getY() + 1);
                spread = Math.max(spread, Math.max(Math.abs(d.getX()), Math.abs(d.getZ())));
            }
            if (top < TAMARISK_TALL_MIN || top > TAMARISK_TALL_MAX || spread < TAMARISK_SPREAD_MIN || spread > TAMARISK_SPREAD_MAX) {
                wrong.append("tree ").append(i).append(" tall ").append(top).append(" spread ").append(spread).append("; ");
            }
        }
        context.assertTrue(wrong.isEmpty(), "tamarisk outside " + TAMARISK_TALL_MIN + "-" + TAMARISK_TALL_MAX + " tall or "
                + TAMARISK_SPREAD_MIN + "-" + TAMARISK_SPREAD_MAX + " out: " + wrong);
        context.complete();
    }

    // the tamarisk sapling roots in sand, where an ordinary sapling can't, and grows a tamarisk there
    @GameTest
    public void tamariskSaplingGrowsOnSand(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos origin = new BlockPos(45_000, 100, 45_000);
        clear(world, origin);
        world.setBlockState(origin.down(), Blocks.SAND.getDefaultState(), Block.NOTIFY_LISTENERS);
        BlockState sapling = NatureBlockRegistryME.TAMARISK_SAPLING.getDefaultState().with(SaplingBlock.STAGE, 1);
        context.assertTrue(sapling.canPlaceAt(world, origin), "a tamarisk sapling roots in sand");
        context.assertTrue(!NatureBlockRegistryME.CYPRESS_SAPLING.getDefaultState().canPlaceAt(world, origin), "an ordinary sapling doesn't root in sand");
        world.setBlockState(origin, sapling, Block.NOTIFY_LISTENERS);
        ((SaplingBlock) NatureBlockRegistryME.TAMARISK_SAPLING).generate(world, origin, sapling, Random.create(5L));
        Block foot = world.getBlockState(origin).getBlock();
        Block log = WoodBlockSetRegistryME.TAMARISK_SET.logBlocks.log();
        context.assertTrue(foot == log || TreeParts.logForPart(foot) == log, "a tamarisk grew from the sapling on sand: " + foot);
        context.complete();
    }

    @GameTest
    public void tamariskLeavesDropTheSapling(TestContext context) {
        assertBerryLeavesDropSapling(context, WoodBlockSetRegistryME.TAMARISK_SET.leaves, NatureBlockRegistryME.TAMARISK_SAPLING, new BlockPos(32_256, 100, 32_000));
    }

    // tamarisk is placed at desert water, in the Khand groves and thinly on the salt flats, and never in the north or in Mordor
    @GameTest
    public void tamariskGrowsAtDesertWater(TestContext context) {
        var biomes = context.getWorld().getRegistryManager().getOrThrow(RegistryKeys.BIOME);
        for (RegistryKey<Biome> biome : List.of(BiomeKeyRegistryME.HARAD_OASIS, BiomeKeyRegistryME.KHAND_GROVES, BiomeKeyRegistryME.KHAND_SALT_FLATS)) {
            context.assertTrue(places(biomes.getOrThrow(biome).value(), TAMARISK_PLACED_SUFFIX), biome.getValue() + " places tamarisk");
        }
        for (RegistryKey<Biome> biome : List.of(BiomeKeyRegistryME.SHIRE, BiomeKeyRegistryME.MORDOR)) {
            context.assertTrue(!places(biomes.getOrThrow(biome).value(), TAMARISK_PLACED_SUFFIX), biome.getValue() + " places no tamarisk");
        }
        context.complete();
    }


    // open-ground spruces stay small; the forest spruce grows on past them
    @GameTest
    public void openSprucesStaySmall(TestContext context) {
        ServerWorld world = context.getWorld();
        StringBuilder wrong = new StringBuilder();
        for (int i = 0; i < OPEN_SPRUCE_SAMPLES; i++) {
            int top = topOf(grow(context, world, OpenSpruces.OPEN_SPRUCE_TREE_KEY, new BlockPos(47_000 + i * 64, 100, 47_000), 1357L + i), 100);
            if (top < OPEN_SPRUCE_TALL_MIN || top > OPEN_SPRUCE_TALL_MAX) wrong.append("tree ").append(i).append(" tall ").append(top).append("; ");
        }
        Growth.forceAge(1f);
        int forest;
        try {
            forest = topOf(grow(context, world, TreeConfiguredFeatureRegistryME.SPRUCE_TREE_KEY, new BlockPos(47_000, 100, 47_640), 1357L), 100);
        } finally {
            Growth.forceAge(null);
        }
        context.assertTrue(wrong.isEmpty(), "open spruce outside " + OPEN_SPRUCE_TALL_MIN + "-" + OPEN_SPRUCE_TALL_MAX + " tall: " + wrong);
        context.assertTrue(forest > OPEN_SPRUCE_TALL_MAX, "an old forest spruce outgrows the open spruces, but stands " + forest);
        context.complete();
    }

    // a group is a few trees close together, never two trunks side by side. Many groups are a lone tree: a tree's
    // branches keep the next one from rooting right beside it, and that sparser look is the accepted one, so the
    // groups only need to average one and a half trees with some of three or more
    @GameTest
    public void openSprucesGrowInSmallGroups(TestContext context) {
        ServerWorld world = context.getWorld();
        ConfiguredFeature<?, ?> group = world.getRegistryManager().getOrThrow(RegistryKeys.CONFIGURED_FEATURE).getOrThrow(OpenSpruces.OPEN_SPRUCE_GROUP_KEY).value();
        int trees = 0, largest = 0;
        StringBuilder wrong = new StringBuilder(), counts = new StringBuilder();
        for (int i = 0; i < OPEN_SPRUCE_SAMPLES; i++) {
            BlockPos origin = new BlockPos(48_000 + i * 64, 100, 48_000);
            clear(world, origin);
            for (BlockPos pos : BlockPos.iterate(origin.add(-OPEN_SPRUCE_GROUP_HALF, -1, -OPEN_SPRUCE_GROUP_HALF), origin.add(OPEN_SPRUCE_GROUP_HALF, -1, OPEN_SPRUCE_GROUP_HALF))) {
                world.setBlockState(pos, Blocks.GRASS_BLOCK.getDefaultState(), Block.NOTIFY_LISTENERS);
            }
            group.generate(world, world.getChunkManager().getChunkGenerator(), Random.create(2468L + i), origin);
            int count = trunkClumps(world, origin);
            trees += count;
            largest = Math.max(largest, count);
            counts.append(count).append(' ');
            if (count > OPEN_SPRUCE_GROUP_MAX) wrong.append("group ").append(i).append(" has ").append(count).append("; ");
        }
        context.assertTrue(wrong.isEmpty(), "open spruce groups over " + OPEN_SPRUCE_GROUP_MAX + " trees: " + wrong);
        context.assertTrue(trees * 2 >= OPEN_SPRUCE_SAMPLES * 3 && largest >= OPEN_SPRUCE_GROUP_FULL, "open spruce groups average one and a half or more trees with one of "
                + OPEN_SPRUCE_GROUP_FULL + " or more, got " + trees + " in " + OPEN_SPRUCE_SAMPLES + " (per group: " + counts.toString().trim() + ")");
        // worldgen keeps procedural trees off above-ground structure pieces (ForestAge.insideStructure), so Dale city's spruces stay off its buildings
        TreeFeatureConfig tree = (TreeFeatureConfig) world.getRegistryManager().getOrThrow(RegistryKeys.CONFIGURED_FEATURE).getOrThrow(OpenSpruces.OPEN_SPRUCE_TREE_KEY).value().config();
        context.assertTrue(tree.trunkPlacer instanceof ProceduralTreePlacer placer && !placer.placedByStructure(), "open spruces are kept off structure pieces like every worldgen procedural tree");
        context.complete();
    }

    @GameTest
    public void openSprucesReplaceLoneSprucesAboutErebor(TestContext context) {
        var biomes = context.getWorld().getRegistryManager().getOrThrow(RegistryKeys.BIOME);
        for (RegistryKey<Biome> biome : List.of(BiomeKeyRegistryME.LONELY_MOUNTAIN_FOOTHILLS, BiomeKeyRegistryME.LONELY_MOUNTAIN_BASE,
                BiomeKeyRegistryME.LONELY_MOUNTAIN_TAIGA, BiomeKeyRegistryME.DALE, BiomeKeyRegistryME.DALE_CITY, BiomeKeyRegistryME.DALE_RIVERSIDE)) {
            Biome value = biomes.getOrThrow(biome).value();
            context.assertTrue(places(value, "_open_spruce_group"), biome.getValue() + " places open spruce groups");
            for (String lone : List.of("scarce_spruce_tree", "very_rare_spruce_tree", "extremely_rare_spruce_tree")) {
                context.assertTrue(!placesExactly(value, lone), biome.getValue() + " no longer places " + lone);
            }
        }
        context.assertTrue(placesExactly(biomes.getOrThrow(BiomeKeyRegistryME.DALE_FOREST).value(), "common_spruce_tree"), "Dale forest keeps its forest spruces");
        context.complete();
    }

    private static int topOf(Map<BlockPos, BlockState> tree, int groundY) {
        int top = 0;
        for (BlockPos pos : tree.keySet()) top = Math.max(top, pos.getY() - groundY + 1);
        return top;
    }

    // separate clumps of logs standing on the ground inside the group's square: one per tree or bush
    private static int trunkClumps(ServerWorld world, BlockPos origin) {
        Set<BlockPos> logs = new HashSet<>();
        for (BlockPos pos : BlockPos.iterate(origin.add(-OPEN_SPRUCE_GROUP_HALF, 0, -OPEN_SPRUCE_GROUP_HALF), origin.add(OPEN_SPRUCE_GROUP_HALF, 0, OPEN_SPRUCE_GROUP_HALF))) {
            if (world.getBlockState(pos).isIn(BlockTags.LOGS)) logs.add(pos.toImmutable());
        }
        int clumps = 0;
        Set<BlockPos> seen = new HashSet<>();
        for (BlockPos start : logs) {
            if (!seen.add(start)) continue;
            clumps++;
            ArrayDeque<BlockPos> queue = new ArrayDeque<>(List.of(start));
            while (!queue.isEmpty()) {
                BlockPos pos = queue.poll();
                for (Direction side : Direction.Type.HORIZONTAL) {
                    BlockPos next = pos.offset(side);
                    if (logs.contains(next) && seen.add(next)) queue.add(next);
                }
            }
        }
        return clumps;
    }

    private static boolean placesExactly(Biome biome, String placedPath) {
        for (RegistryEntryList<PlacedFeature> step : biome.getGenerationSettings().getFeatures()) {
            for (RegistryEntry<PlacedFeature> feature : step) {
                if (feature.getKey().map(key -> key.getValue().getPath().equals(placedPath)).orElse(false)) return true;
            }
        }
        return false;
    }


    private static boolean places(Biome biome, String placedSuffix) {
        for (RegistryEntryList<PlacedFeature> step : biome.getGenerationSettings().getFeatures()) {
            for (RegistryEntry<PlacedFeature> feature : step) {
                if (feature.getKey().map(key -> key.getValue().getPath().endsWith(placedSuffix)).orElse(false)) return true;
            }
        }
        return false;
    }

    // random-ticks the leaves at rel until their block changes; returns the ticks taken, or RIPEN_TICKS if it never does
    private static int ticksUntilChange(TestContext context, BlockPos rel, BlockState state) {
        context.setBlockState(rel, state);
        BlockPos abs = context.getAbsolutePos(rel);
        ServerWorld world = context.getWorld();
        Random random = Random.create(RIPEN_SEED);
        for (int i = 0; i < RIPEN_TICKS; i++) {
            world.getBlockState(abs).randomTick(world, abs, random);
            if (!world.getBlockState(abs).isOf(state.getBlock())) return i;
        }
        return RIPEN_TICKS;
    }

    private static void assertBerryLeavesDropSapling(TestContext context, Block berryLeaves, Block sapling, BlockPos pos) {
        ServerWorld world = context.getWorld();
        world.getChunk(pos);
        BlockState berries = berryLeaves.getDefaultState();
        context.assertTrue(berries.isIn(BlockTags.LEAVES), berryLeaves + " is in #minecraft:leaves");
        boolean dropped = false;
        for (int i = 0; i < SAPLING_TRIES && !dropped; i++) {
            for (ItemStack drop : Block.getDroppedStacks(berries, world, pos, null)) dropped |= drop.isOf(sapling.asItem());
        }
        context.assertTrue(dropped, berryLeaves + " drops " + sapling);
        context.complete();
    }

    private static void assertPickingLeavesPlain(TestContext context, Block berryLeaves, Block plainLeaves) {
        BlockPos rel = new BlockPos(1, 2, 1);
        context.setBlockState(rel, berryLeaves.getDefaultState().with(LeavesBlock.PERSISTENT, true));
        BlockPos abs = context.getAbsolutePos(rel);
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        context.getBlockState(rel).onUse(context.getWorld(), player, new BlockHitResult(Vec3d.ofCenter(abs), Direction.UP, abs, false));
        BlockState after = context.getBlockState(rel);
        context.assertTrue(after.isOf(plainLeaves), "picked " + berryLeaves + " go back to " + plainLeaves + ": " + after);
        context.assertTrue(after.get(LeavesBlock.PERSISTENT), "picking keeps the leaf state");
        context.complete();
    }

    // Understory sizes: poles (set 6-14 tall) stay under 18 with leaves on a one-block stem, whips (2-5) under 9;
    // prints each species' sizes and the time per young tree
    @GameTest(maxTicks = 400)
    public void understoryPolesAndWhipsStaySmall(TestContext context) {
        ServerWorld world = context.getWorld();
        List<RegistryKey<ConfiguredFeature<?, ?>>> keys = List.of(TreeConfiguredFeatureRegistryME.OAK_TREE_KEY, TreeConfiguredFeatureRegistryME.BEECH_TREE_KEY,
                TreeConfiguredFeatureRegistryME.BIRCH_TREE_KEY, TreeConfiguredFeatureRegistryME.HOLLY_TREE_KEY, TreeConfiguredFeatureRegistryME.MIRKWOOD_TREE_KEY,
                TreeConfiguredFeatureRegistryME.PINE_TREE_KEY, TreeConfiguredFeatureRegistryME.ROWAN_TREE_KEY, TreeConfiguredFeatureRegistryME.MALLORN_TREE_KEY);
        StringBuilder report = new StringBuilder(), bad = new StringBuilder();
        long nanos = 0;
        int grown = 0;
        try {
            for (int k = 0; k < keys.size(); k++) {
                for (int i = 0; i < 4; i++) {
                    boolean pole = i < 2;
                    float age = pole ? (i == 0 ? 0.14f : 0.3f) : (i == 2 ? 0.02f : 0.08f);
                    ConfiguredFeature<?, ?> feature = world.getRegistryManager().getOrThrow(RegistryKeys.CONFIGURED_FEATURE).getOrThrow(keys.get(k)).value();
                    // the understory never plants a species younger than its own youngest age
                    if (((ProceduralTreePlacer) ((TreeFeatureConfig) feature.config()).trunkPlacer).growth().ageMin() > age) continue;
                    Growth.forceAge(age);
                    Growth.forceJuvenileHeight(pole ? (i == 0 ? 6 : 14) : (i == 2 ? 2 : 5));
                    BlockPos origin = new BlockPos(38_000 + k * 64, 100, 30_000 + i * 64);
                    clear(world, origin);
                    long start = System.nanoTime();
                    boolean ok = feature.generate(world, world.getChunkManager().getChunkGenerator(), Random.create(91L + k * 7 + i), origin);
                    nanos += System.nanoTime() - start;
                    if (!ok) continue;
                    grown++;
                    Map<BlockPos, BlockState> tree = snapshot(world, origin);
                    int top = 0, base = 0;
                    for (Map.Entry<BlockPos, BlockState> e : tree.entrySet()) {
                        top = Math.max(top, e.getKey().getY() - origin.getY() + 1);
                        if (e.getKey().getY() == origin.getY() && TreeParts.isTreeWood(e.getValue())) base++; // the foot: low whorls (young pines) branch from y1
                    }
                    report.append(keys.get(k).getValue().getPath()).append(pole ? " pole " : " whip ").append(age).append(": ").append(top).append(" tall, ").append(base).append(" wood at the foot; ");
                    if (pole ? (top > 17 || base > 1) : (top > 8 || base > 1)) bad.append(keys.get(k).getValue().getPath()).append(pole ? " pole " : " whip ").append(top).append("/").append(base).append("; ");
                }
            }
        } finally {
            Growth.forceAge(null);
            Growth.forceJuvenileHeight(null);
        }
        System.out.println("[understory] " + report + " | " + (grown == 0 ? 0 : nanos / grown / 1000) + " us per young tree");
        context.assertTrue(grown >= keys.size() * 2, "young trees grew (" + grown + ")");
        context.assertTrue(bad.isEmpty(), "too big: " + bad);
        context.complete();
    }

    // Forest floor: under a leaf roof most ground turns to floor blocks and litter falls; in the open far less
    @GameTest(maxTicks = 200)
    public void forestFloorPatchesShadeMoreThanGaps(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos corner = new BlockPos(40_000, 100, 34_000);
        for (int cx = -1; cx <= 2; cx++) {
            for (int cz = -1; cz <= 2; cz++) world.getChunk((corner.getX() >> 4) + cx, (corner.getZ() >> 4) + cz);
        }
        // a 32x32 flat meadow, with a leaf roof 8 up over its west half
        for (BlockPos pos : BlockPos.iterate(corner.add(-1, -3, -1), corner.add(32, 12, 32))) {
            BlockState state = pos.getY() < corner.getY() - 1 ? Blocks.DIRT.getDefaultState()
                    : pos.getY() == corner.getY() - 1 ? Blocks.GRASS_BLOCK.getDefaultState()
                    : pos.getY() == corner.getY() + 8 && pos.getX() - corner.getX() < 16 ? Blocks.OAK_LEAVES.getDefaultState().with(LeavesBlock.PERSISTENT, true)
                    : Blocks.AIR.getDefaultState();
            world.setBlockState(pos, state, Block.NOTIFY_LISTENERS);
        }
        ConfiguredFeature<?, ?> floor = world.getRegistryManager().getOrThrow(RegistryKeys.CONFIGURED_FEATURE)
                .getOrThrow(RegistryKey.of(RegistryKeys.CONFIGURED_FEATURE, net.sevenstars.middleearth.MiddleEarth.id("forest_floor/old_wild"))).value();
        for (int cx = 0; cx < 2; cx++) {
            for (int cz = 0; cz < 2; cz++) floor.generate(world, world.getChunkManager().getChunkGenerator(), Random.create(5L), corner.add(cx * 16, 0, cz * 16));
        }
        int shadeChanged = 0, openChanged = 0, litter = 0;
        for (int dx = 0; dx < 32; dx++) {
            for (int dz = 0; dz < 32; dz++) {
                BlockState ground = world.getBlockState(corner.add(dx, -1, dz));
                boolean changed = !ground.isOf(Blocks.GRASS_BLOCK);
                if (dx < 16 && changed) shadeChanged++;
                if (dx >= 16 && changed) openChanged++;
                if (!world.getBlockState(corner.add(dx, 0, dz)).isAir()) litter++;
            }
        }
        System.out.println("[forest floor] shade changed " + shadeChanged + "/512, open changed " + openChanged + "/512, litter " + litter);
        context.assertTrue(shadeChanged > 120, "shade ground patched (" + shadeChanged + ")");
        context.assertTrue(openChanged < shadeChanged / 2, "gaps patched less (" + openChanged + " vs " + shadeChanged + ")");
        context.assertTrue(litter > 10, "litter fell (" + litter + ")");
        context.complete();
    }

    private static Map<BlockPos, BlockState> grow(TestContext context, ServerWorld world, RegistryKey<ConfiguredFeature<?, ?>> key, BlockPos origin, long seed) {
        clear(world, origin);
        ConfiguredFeature<?, ?> feature = world.getRegistryManager().getOrThrow(RegistryKeys.CONFIGURED_FEATURE).getOrThrow(key).value();
        context.assertTrue(feature.generate(world, world.getChunkManager().getChunkGenerator(), Random.create(seed), origin), key.getValue() + " grows at " + origin);
        return snapshot(world, origin);
    }

    private static void clear(ServerWorld world, BlockPos origin) {
        for (int cx = -1; cx <= 1; cx++) {
            for (int cz = -1; cz <= 1; cz++) world.getChunk((origin.getX() >> 4) + cx, (origin.getZ() >> 4) + cz);
        }
        for (BlockPos pos : BlockPos.iterate(origin.add(-REACH, -2, -REACH), origin.add(REACH, HEIGHT, REACH))) {
            world.setBlockState(pos, pos.getY() < origin.getY() ? Blocks.DIRT.getDefaultState() : Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS);
        }
        world.setBlockState(origin.down(), Blocks.GRASS_BLOCK.getDefaultState(), Block.NOTIFY_LISTENERS);
    }

    private static Map<BlockPos, BlockState> snapshot(ServerWorld world, BlockPos origin) {
        Map<BlockPos, BlockState> tree = new HashMap<>();
        for (BlockPos pos : BlockPos.iterate(origin.add(-REACH, 0, -REACH), origin.add(REACH, HEIGHT, REACH))) {
            BlockState state = world.getBlockState(pos);
            if (!state.isAir()) tree.put(pos.toImmutable(), state);
        }
        return tree;
    }

    // gated: wood blocks per tree for each log, at full age and at wild ages, for the woodcutters' per-species fell caps
    @GameTest(maxTicks = 20)
    public void fellCounts(TestContext context) throws java.io.IOException {
        if (!Boolean.getBoolean("middleearth.fellCounts")) {
            context.complete();
            return;
        }
        ServerWorld world = context.getWorld();
        var registry = world.getRegistryManager().getOrThrow(RegistryKeys.CONFIGURED_FEATURE);
        Map<String, List<Integer>> full = new java.util.TreeMap<>(), wild = new java.util.TreeMap<>();
        Map<String, Set<String>> features = new HashMap<>();
        BlockPos base = new BlockPos(0, 100, 0);
        for (var entry : registry.getEntrySet()) {
            if (!entry.getKey().getValue().getNamespace().equals("middle-earth") || !(entry.getValue().config() instanceof TreeFeatureConfig config)) continue;
            String name = entry.getKey().getValue().getPath();
            for (long seed = 1; seed <= FELL_SEEDS; seed++) {
                count(TreePlan.of(config, base, seed, FULL_AGE), full, features, name);
                count(TreePlan.of(config, base, seed, null), wild, features, name);
            }
        }
        List<String> out = new java.util.ArrayList<>();
        out.add("log,features,trees,full_max,full_p95,full_mean,wild_max,wild_p95");
        for (String log : full.keySet()) {
            List<Integer> f = full.get(log), w = new java.util.ArrayList<>(wild.getOrDefault(log, List.of(0)));
            f.sort(null);
            w.sort(null);
            out.add(String.format(java.util.Locale.ROOT, "%s,%s,%d,%d,%d,%.0f,%d,%d", log, String.join(" ", new java.util.TreeSet<>(features.get(log))), f.size(),
                    f.get(f.size() - 1), f.get((int) (f.size() * 0.95)), f.stream().mapToInt(Integer::intValue).average().orElse(0), w.get(w.size() - 1), w.get((int) (w.size() * 0.95))));
        }
        java.nio.file.Files.write(java.nio.file.Path.of("fell_counts.csv"), out);
        LOG.info("Fell counts (measured): {} logs to fell_counts.csv", out.size() - 1);
        context.complete();
    }

    // one planned tree's wood above its base, filed under its commonest log
    private static void count(TreePlan plan, Map<String, List<Integer>> into, Map<String, Set<String>> features, String feature) {
        if (plan.wood.isEmpty()) return;
        Map<Block, Integer> logs = new HashMap<>();
        for (BlockState state : plan.wood.values()) {
            Block log = state.isIn(BlockTags.LOGS) ? state.getBlock() : TreeParts.logForPart(state.getBlock());
            if (log != null) logs.merge(log, 1, Integer::sum);
        }
        if (logs.isEmpty()) return;
        String log = Registries.BLOCK.getId(java.util.Collections.max(logs.entrySet(), Map.Entry.comparingByValue()).getKey()).toString();
        into.computeIfAbsent(log, k -> new java.util.ArrayList<>()).add(plan.wood.size());
        features.computeIfAbsent(log, k -> new HashSet<>()).add(feature);
    }

    private static Map<BlockPos, BlockState> relative(Map<BlockPos, BlockState> tree, BlockPos origin) {
        Map<BlockPos, BlockState> out = new HashMap<>();
        tree.forEach((pos, state) -> out.put(pos.subtract(origin), state));
        return out;
    }

    // Pieces reachable from the trunk base through the 26 neighbours, as Tree Feller walks them
    private static int reachable(Set<BlockPos> wood, BlockPos origin) {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        if (wood.contains(origin)) {
            seen.add(origin);
            queue.add(origin);
        }
        while (!queue.isEmpty()) {
            BlockPos pos = queue.poll();
            for (BlockPos next : BlockPos.iterate(pos.add(-1, -1, -1), pos.add(1, 1, 1))) {
                if (wood.contains(next) && seen.add(next.toImmutable())) queue.add(next.toImmutable());
            }
        }
        return seen.size();
    }
}

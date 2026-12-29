package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.SaplingBlock;
import net.minecraft.item.BoneMealItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.gen.feature.ConfiguredFeature;
import net.minecraft.world.gen.feature.TreeFeatureConfig;
import net.sevenstars.middleearth.block.special.plants.FruitLeavesBlock;
import net.sevenstars.middleearth.features.building.WoodBlockSetRegistryME;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.TreeConfiguredFeatureRegistryME;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.parts.TreeFelling;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.parts.TreeParts;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.procedural.Growth;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.procedural.TreeAgeing;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.procedural.TreePlan;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.trunks.ProceduralTreePlacer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The shared tree-felling search (Tree Feller and woodcutters), the felling tags, and a gated check that saplings
 * grown by random tick and by bonemeal match a worldgen tree of their species.
 */
public class TreeFellingTests {
    private static final Logger LOG = LoggerFactory.getLogger("middle-earth-tree-tests");
    private static final int BIG_LIMIT = 4096, SMALL_LIMIT = 10, BEAM_LENGTH = 20;
    // pads sit at chunk centres, one chunk round each loaded: room for a tree 24 blocks across
    private static final int PAD_SPACING = 96, PAD_REACH = 12, PAD_DEPTH = 6, SNAP_REACH = 23, SNAP_HEIGHT = 64;
    private static final int TICK_TRIES = 400, BONEMEAL_TRIES = 80, MAX_AGE_STEPS = 40;

    @GameTest
    public void fellingTagsCoverTheirBlocks(TestContext context) {
        List<String> missing = new ArrayList<>();
        for (Block block : Registries.BLOCK) {
            if (block instanceof FruitLeavesBlock && !block.getDefaultState().isIn(TreeFelling.FRUIT_LEAVES)) missing.add(Registries.BLOCK.getId(block).toString());
        }
        context.assertTrue(missing.isEmpty(), "fruit leaves outside #fruit_leaves: " + missing);
        Block mallorn = WoodBlockSetRegistryME.MALLORN_SET.logBlocks.log();
        context.assertTrue(mallorn.getDefaultState().isIn(TreeFelling.NO_FELLING_LOGS), "mallorn is never felled");
        var biomes = context.getWorld().getRegistryManager().getOrThrow(RegistryKeys.BIOME);
        for (String name : List.of("fangorn", "lothlorien", "the_old_forest")) {
            var entry = biomes.getOptional(RegistryKey.of(RegistryKeys.BIOME, Identifier.of("middle-earth", name)));
            context.assertTrue(entry.isPresent() && entry.get().isIn(TreeFelling.NO_FELLING), name + " is in #no_felling");
        }
        context.assertTrue(TreeParts.saplingFor(Blocks.OAK_LOG) == Blocks.OAK_SAPLING, "oak logs replant oak saplings");
        context.assertTrue(TreeParts.saplingFor(WoodBlockSetRegistryME.BEECH_SET.logBlocks.bough()) == WoodBlockSetRegistryME.BEECH_SET.sapling,
                "a bough replants its own wood's sapling");
        context.complete();
    }

    @GameTest
    public void fellingTakesTheTreeAndStopsAtRefusedBlocks(TestContext context) {
        ServerWorld world = context.getWorld();
        TreeFeatureConfig config = (TreeFeatureConfig) world.getRegistryManager().getOrThrow(RegistryKeys.CONFIGURED_FEATURE)
                .getOrThrow(TreeConfiguredFeatureRegistryME.OAK_TREE_KEY).value().config();
        BlockPos base = padAt(world, 0, 0);
        TreePlan plan = TreePlan.of(config, base, 1L, ((ProceduralTreePlacer) config.trunkPlacer).growth().ageMax());
        plan.place(world, null);
        world.setBlockState(base, Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS); // the cut block is already broken when the search runs

        Set<BlockPos> expected = new HashSet<>(plan.wood.keySet());
        expected.remove(base);
        TreeFelling.Fell whole = TreeFelling.connected(world, base, BIG_LIMIT, TreeFelling.ANY);
        context.assertEquals(expected, new HashSet<>(whole.blocks()), "the search finds every piece of the tree");
        context.assertTrue(!whole.capped() && !whole.refused(), "a lone tree is neither capped nor refused");
        for (int i = 1; i < whole.blocks().size(); i++) {
            context.assertTrue(whole.blocks().get(i - 1).getY() >= whole.blocks().get(i).getY(), "highest blocks come first");
        }

        // a player's beam from low on the trunk out past the crown: refused, not taken, and nothing past it is reached
        BlockPos trunk = plan.wood.keySet().stream().filter(p -> p.getY() == base.getY() + 2)
                .min((a, b) -> Integer.compare(a.getManhattanDistance(base), b.getManhattanDistance(base))).orElseThrow();
        Set<BlockPos> placed = new HashSet<>();
        for (int i = 1; i <= BEAM_LENGTH; i++) {
            BlockPos beam = trunk.east(i);
            if (plan.wood.containsKey(beam)) continue;
            world.setBlockState(beam, Blocks.OAK_LOG.getDefaultState(), Block.NOTIFY_LISTENERS);
            placed.add(beam);
        }
        TreeFelling.Fell guarded = TreeFelling.connected(world, base, BIG_LIMIT, (pos, state) -> !placed.contains(pos));
        context.assertTrue(guarded.refused(), "a refused block touching the tree is reported");
        context.assertTrue(guarded.blocks().stream().noneMatch(placed::contains), "refused blocks are never taken");
        context.assertTrue(guarded.blocks().stream().allMatch(expected::contains), "nothing past a refused block is reached");

        TreeFelling.Fell small = TreeFelling.connected(world, base, SMALL_LIMIT, TreeFelling.ANY);
        context.assertTrue(small.capped() && small.blocks().size() == SMALL_LIMIT, "a tree bigger than the limit is capped at it");
        context.complete();
    }

    // gated: every Middle-earth sapling grown by random tick and by bonemeal, compared with worldgen trees of the
    // same feature and seed at the same age and at full age; differences go to sapling_parity.csv
    @GameTest(maxTicks = 20)
    public void saplingParity(TestContext context) throws IOException {
        if (!Boolean.getBoolean("middleearth.saplingParity")) {
            context.complete();
            return;
        }
        ServerWorld world = context.getWorld();
        List<String> rows = new ArrayList<>();
        rows.add("sapling,path,grew,why_not,feature,recorded,planned_mismatch,young_age,full_outcome,full_age,"
                + Stats.HEADER.replace("#", "young") + "," + Stats.HEADER.replace("#", "full"));
        int column = 0, grown = 0;
        for (Block block : Registries.BLOCK) {
            if (!(block instanceof SaplingBlock sapling) || !Registries.BLOCK.getId(block).getNamespace().equals("middle-earth")) continue;
            for (Growing path : Growing.values()) {
                String row = parityRow(world, sapling, path, column);
                if (row.contains(",true,")) grown++;
                rows.add(row);
            }
            column++;
        }
        Files.write(Path.of("sapling_parity.csv"), rows);
        LOG.info("Sapling parity (measured): {} saplings, {} of {} growths took, to sapling_parity.csv", column, grown, rows.size() - 1);
        context.assertTrue(column > 0, "found Middle-earth saplings");
        context.complete();
    }

    private enum Growing { RANDOM_TICK, BONEMEAL }

    private static String parityRow(ServerWorld world, SaplingBlock sapling, Growing path, int column) {
        String name = Registries.BLOCK.getId(sapling).getPath();
        String head = name + "," + path.name().toLowerCase(Locale.ROOT) + ",";
        int row = path.ordinal() * 3;
        BlockPos pos = padAt(world, column, row);
        world.setBlockState(pos, sapling.getDefaultState(), Block.NOTIFY_ALL);
        Random random = Random.create(name.hashCode() * 31L + path.ordinal());
        boolean grew = path == Growing.RANDOM_TICK ? growByTicks(world, pos, sapling, random) : growByBonemeal(world, pos, sapling);
        if (!grew) return head + "false," + whyNot(world, pos) + ",,,,,,," + Stats.EMPTY + "," + Stats.EMPTY;

        TreeAgeing.TreeRecord record = TreeAgeing.find(world, pos);
        if (record == null) return head + "true,,,false,,,,," + Stats.EMPTY + "," + Stats.EMPTY;
        var registry = world.getRegistryManager().getOrThrow(RegistryKeys.CONFIGURED_FEATURE);
        ConfiguredFeature<?, ?> feature = registry.getOrThrow(record.feature()).value();
        TreeFeatureConfig config = (TreeFeatureConfig) feature.config();
        int mismatch = mismatch(world, TreePlan.of(config, pos, record.seed(), record.age()));
        Stats youngSapling = Stats.of(world, pos);
        Stats youngWorldgen = worldgenTwin(world, feature, record.seed(), record.age(), padAt(world, column, row + 1));

        TreeAgeing.Outcome outcome = TreeAgeing.Outcome.GROWN;
        TreeAgeing.TreeRecord aged = record;
        for (int step = 0; step < MAX_AGE_STEPS && outcome == TreeAgeing.Outcome.GROWN; step++) {
            outcome = TreeAgeing.age(world, aged, () -> true);
            TreeAgeing.TreeRecord next = TreeAgeing.find(world, pos);
            if (next != null) aged = next;
        }
        Stats fullSapling = Stats.of(world, pos);
        Stats fullWorldgen = worldgenTwin(world, feature, aged.seed(), aged.age(), padAt(world, column, row + 2));
        return head + "true,," + record.feature().getValue().getPath() + ",true," + mismatch + "," + fmt(record.age()) + "," + outcome
                + "," + fmt(aged.age()) + "," + youngSapling.against(youngWorldgen) + "," + fullSapling.against(fullWorldgen);
    }

    // the vanilla random tick only grows a sapling in light 9+, one tick in seven; it passes the second stage to generate
    private static boolean growByTicks(ServerWorld world, BlockPos pos, SaplingBlock sapling, Random random) {
        for (int i = 0; i < TICK_TRIES && world.getBlockState(pos).isOf(sapling); i++) world.getBlockState(pos).randomTick(world, pos, random);
        return !world.getBlockState(pos).isOf(sapling);
    }

    private static boolean growByBonemeal(ServerWorld world, BlockPos pos, SaplingBlock sapling) {
        ItemStack stack = new ItemStack(Items.BONE_MEAL, 64);
        for (int i = 0; i < BONEMEAL_TRIES && world.getBlockState(pos).isOf(sapling); i++) {
            if (stack.isEmpty()) stack = new ItemStack(Items.BONE_MEAL, 64);
            BoneMealItem.useOnFertilizable(stack, world, pos);
        }
        return !world.getBlockState(pos).isOf(sapling);
    }

    // why a sapling stayed: light and stage for the tick path, then whether its own tree grows when asked directly
    private static String whyNot(ServerWorld world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        String stage = state.contains(SaplingBlock.STAGE) ? "stage " + state.get(SaplingBlock.STAGE) : "no stage";
        String light = "light " + world.getLightLevel(pos.up());
        String name = Registries.BLOCK.getId(state.getBlock()).getPath();
        var registry = world.getRegistryManager().getOrThrow(RegistryKeys.CONFIGURED_FEATURE);
        ConfiguredFeature<?, ?> feature = registry.get(Identifier.of("middle-earth", name.replace("_sapling", "_tree")));
        String direct;
        if (feature == null) direct = "no " + name.replace("_sapling", "_tree");
        else if (!TreeAgeing.isProcedural(feature)) direct = "not procedural";
        else {
            Growth.setGrowingSapling(true);
            try {
                direct = TreeAgeing.growSapling(world, feature, Random.create(1L), pos.south(PAD_REACH / 2)) ? "grows when asked directly" : "refuses directly too";
            } finally {
                Growth.setGrowingSapling(false);
            }
        }
        return (stage + "; " + light + "; " + direct).replace(',', ';');
    }

    // a worldgen tree of the feature on its own pad: the feature placed as worldgen places it, at a forced age
    private static Stats worldgenTwin(ServerWorld world, ConfiguredFeature<?, ?> feature, long seed, float age, BlockPos pos) {
        Growth.forceAge(age);
        try {
            feature.generate(world, world.getChunkManager().getChunkGenerator(), Random.create(seed), pos);
        } finally {
            Growth.forceAge(null);
        }
        return Stats.of(world, pos);
    }

    // planned wood and leaves not standing where the plan puts them
    private static int mismatch(ServerWorld world, TreePlan plan) {
        int misses = 0;
        for (Map.Entry<BlockPos, BlockState> e : plan.wood.entrySet()) if (!world.getBlockState(e.getKey()).isOf(e.getValue().getBlock())) misses++;
        for (Map.Entry<BlockPos, BlockState> e : plan.leaves.entrySet()) if (!world.getBlockState(e.getKey()).isOf(e.getValue().getBlock())) misses++;
        return misses;
    }

    // a clear pad at a chunk centre with grass on dirt, the chunks round it loaded
    private static BlockPos padAt(ServerWorld world, int column, int row) {
        BlockPos origin = new BlockPos(44_000 + column * PAD_SPACING + 8, 100, 44_000 + row * PAD_SPACING + 8);
        for (int cx = -1; cx <= 1; cx++) {
            for (int cz = -1; cz <= 1; cz++) world.getChunk((origin.getX() >> 4) + cx, (origin.getZ() >> 4) + cz);
        }
        for (BlockPos pos : BlockPos.iterate(origin.add(-PAD_REACH, -PAD_DEPTH, -PAD_REACH), origin.add(PAD_REACH, -1, PAD_REACH))) {
            world.setBlockState(pos, Blocks.DIRT.getDefaultState(), Block.NOTIFY_LISTENERS);
        }
        for (BlockPos pos : BlockPos.iterate(origin.add(-PAD_REACH, -1, -PAD_REACH), origin.add(PAD_REACH, -1, PAD_REACH))) {
            world.setBlockState(pos, Blocks.GRASS_BLOCK.getDefaultState(), Block.NOTIFY_LISTENERS);
        }
        return origin;
    }

    private static String fmt(float value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    // one standing tree's shape relative to its base: wood above and below ground, height, crown spread, leaves
    private record Stats(int woodAbove, int woodBelow, int height, int spread, int leaves, Set<BlockPos> cells) {
        static final String HEADER = "#_wood_s,#_wood_w,#_roots_s,#_roots_w,#_height_s,#_height_w,#_spread_s,#_spread_w,#_leaves_s,#_leaves_w,#_same_cells";
        static final String EMPTY = ",,,,,,,,,,";

        static Stats of(ServerWorld world, BlockPos base) {
            int above = 0, below = 0, height = 0, spread = 0, leaves = 0;
            Set<BlockPos> cells = new HashSet<>();
            for (BlockPos pos : BlockPos.iterate(base.add(-SNAP_REACH, -PAD_DEPTH, -SNAP_REACH), base.add(SNAP_REACH, SNAP_HEIGHT, SNAP_REACH))) {
                BlockState state = world.getBlockState(pos);
                boolean wood = TreeParts.isTreeWood(state), leaf = state.isIn(BlockTags.LEAVES);
                if (!wood && !leaf) continue;
                BlockPos rel = pos.subtract(base);
                cells.add(rel);
                if (wood && rel.getY() < 0) below++;
                else if (wood) above++;
                else leaves++;
                height = Math.max(height, rel.getY());
                spread = Math.max(spread, Math.max(Math.abs(rel.getX()), Math.abs(rel.getZ())));
            }
            return new Stats(above, below, height, spread, leaves, cells);
        }

        String against(Stats w) {
            Set<BlockPos> union = new HashSet<>(cells);
            union.addAll(w.cells);
            Set<BlockPos> same = new HashSet<>(cells);
            same.retainAll(w.cells);
            return woodAbove + "," + w.woodAbove + "," + woodBelow + "," + w.woodBelow + "," + height + "," + w.height + "," + spread + "," + w.spread
                    + "," + leaves + "," + w.leaves + "," + (union.isEmpty() ? "" : fmt(100f * same.size() / union.size()));
        }
    }
}

package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.structure.StructurePlacementData;
import net.minecraft.structure.StructureTemplate;
import net.minecraft.structure.processor.StructureProcessor;
import net.minecraft.structure.processor.StructureProcessorList;
import net.minecraft.test.TestContext;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3i;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.gen.structure.Structure;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.entjars.EntJarBlock;
import net.sevenstars.middleearth.features.entjars.EntJars;
import net.sevenstars.middleearth.features.generation.map.MiddleEarthMapConfigs;
import net.sevenstars.middleearth.features.generation.placement.SitedSpread;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/** The Ent-house templates: each core has its parts' joints and the builder's shape (bay, back wall, basin, rowan
 * ring); the processors roll the jars, stone, floor and moss in the builder's shares; Wellinghall's site comes from
 * its structure set; and the spring still runs after the templates are placed. */
public class EntHouseTests {
    private static final int SITE_X = 46928, SITE_Z = 45584;
    private static final int ITERATION_4_SITE_CHUNK_X = 5866, ITERATION_4_SITE_CHUNK_Z = 5698;
    private static final int SAMPLES = 5000, GRID = 25, SPRING_TICKS = 200;
    private static final double SHARE_TOLERANCE = 0.02;
    private static final int RING_GAP = 5, RING_DEPTH = 4;

    private record Size(String name, int radius, int wall, int jars, int rowans) {}

    private static final List<Size> SIZES = List.of(new Size("lesser", 8, 5, 4, 6), new Size("great", 13, 8, 6, 9));

    @GameTest
    public void coresHaveTheirJointsAndShape(TestContext context) {
        for (Size size : SIZES) {
            StructureTemplate core = template(context, size.name + "/core");
            Map<String, Integer> joints = new HashMap<>();
            for (StructureTemplate.JigsawBlockInfo jigsaw : core.getJigsawInfos(BlockPos.ORIGIN, BlockRotation.NONE)) {
                joints.merge(jigsaw.name().getPath(), 1, Integer::sum);
                context.assertTrue(context.getWorld().getRegistryManager().getOrThrow(RegistryKeys.TEMPLATE_POOL).contains(jigsaw.pool())
                        || jigsaw.pool().getValue().getPath().equals("empty"), size.name + " core joins a missing pool " + jigsaw.pool().getValue());
            }
            context.assertTrue(joints.getOrDefault("jar_spot", 0) == size.jars, size.name + " has " + joints.get("jar_spot") + " jar spots");
            context.assertTrue(joints.getOrDefault("rowan_spot", 0) == size.rowans, size.name + " has " + joints.get("rowan_spot") + " rowan spots");
            context.assertTrue(joints.getOrDefault("table_spot", 0) == 1 && joints.getOrDefault("canopy_spot", 0) == 1, size.name + " lacks its table or canopy joint");
            shape(context, size, core);
        }
        context.complete();
    }

    // the builder's shape, measured on the floor row and above: the bay disc, the bank's back height, the basin, the ring
    private static void shape(TestContext context, Size size, StructureTemplate core) {
        Vec3i dim = core.getSize();
        context.assertTrue(dim.getX() == dim.getZ() && dim.getX() % 2 == 1, size.name + " core is not square about its middle");
        int c = dim.getX() / 2;
        int bay = 0;
        for (StructureTemplate.StructureBlockInfo info : blocks(core, Blocks.SMOOTH_STONE))
            if (info.pos().getY() == 0) bay = Math.max(bay, (int) Math.ceil(Math.sqrt(sq(info.pos().getX() - c) + sq(info.pos().getZ() - c))));
        context.assertTrue(Math.abs(bay - size.radius) <= 1, size.name + " bay radius " + bay);
        int wallTop = blocks(core, Blocks.GRASS_BLOCK).stream().filter(i -> i.pos().getX() - c >= size.radius).mapToInt(i -> i.pos().getY()).max().orElse(-1);
        context.assertTrue(Math.abs(wallTop - size.wall) <= 1, size.name + " back wall top " + wallTop);
        double basinX = blocks(core, Blocks.WATER).stream().filter(i -> i.pos().getY() == 1).mapToInt(i -> i.pos().getX() - c).average().orElse(-99);
        context.assertTrue(Math.abs(basinX - (size.radius - 2)) <= 1, size.name + " basin at " + basinX);
        for (StructureTemplate.JigsawBlockInfo jigsaw : core.getJigsawInfos(BlockPos.ORIGIN, BlockRotation.NONE)) {
            if (!jigsaw.name().getPath().equals("rowan_spot")) continue;
            double d = Math.sqrt(sq(jigsaw.info().pos().getX() - c) + sq(jigsaw.info().pos().getZ() - c));
            context.assertTrue(d >= size.radius + RING_GAP - 1 && d <= size.radius + RING_GAP + RING_DEPTH + 1, size.name + " rowan spot off the ring at " + d);
        }
    }

    @GameTest
    public void processorsRollTheBuildersShares(TestContext context) {
        List<StructureProcessor> processors = context.getWorld().getRegistryManager().getOrThrow(RegistryKeys.PROCESSOR_LIST)
                .getOptional(RegistryKey.of(RegistryKeys.PROCESSOR_LIST, MiddleEarth.id("ent_house"))).map(e -> e.value().getList()).orElseThrow(() -> new AssertionError("no ent_house processor list"));
        for (EntJarBlock.Content draught : List.of(EntJarBlock.Content.DEEP_ROOT, EntJarBlock.Content.CLEAR_SPRING)) {
            BlockState full = EntJars.ENT_JAR.getDefaultState().with(EntJarBlock.CONTENT, draught).with(EntJarBlock.LEVEL, 4);
            Map<BlockState, Integer> seen = tally(context, processors, full, s -> s);
            context.assertTrue(seen.size() == 6, draught.asString() + " jars rolled " + seen.size() + " outcomes");
            seen.forEach((state, n) -> share(context, n, 1 / 6.0, draught.asString() + " " + state));
        }
        Map<Block, Integer> stone = tally(context, processors, Blocks.STONE.getDefaultState(), BlockState::getBlock);
        share(context, stone.getOrDefault(Blocks.STONE, 0), 0.45, "wall stone");
        share(context, stone.getOrDefault(Blocks.MOSSY_COBBLESTONE, 0), 0.35, "wall mossy cobble");
        share(context, stone.getOrDefault(Blocks.ANDESITE, 0), 0.20, "wall andesite");
        Map<Block, Integer> floor = tally(context, processors, Blocks.SMOOTH_STONE.getDefaultState(), BlockState::getBlock);
        share(context, floor.getOrDefault(Blocks.MOSSY_COBBLESTONE, 0), 0.5, "bay floor mossy cobble");
        share(context, floor.getOrDefault(Blocks.STONE, 0), 0.5, "bay floor stone");
        Map<Block, Integer> moss = tally(context, processors, Blocks.MOSS_CARPET.getDefaultState(), BlockState::getBlock);
        share(context, moss.getOrDefault(Blocks.MOSS_CARPET, 0), 0.55, "moss carpet");
        context.complete();
    }

    @GameTest
    public void wellinghallSiteComesFromItsSet(TestContext context) {
        ServerWorld world = context.getWorld();
        Structure wellinghall = world.getRegistryManager().getOrThrow(RegistryKeys.STRUCTURE).get(MiddleEarth.id("wellinghall"));
        context.assertTrue(wellinghall != null, "Wellinghall is not registered");
        Optional<BlockPos> site = SitedSpread.site(SitedStructureTests.structureContext(world, new ChunkPos(0, 0)), wellinghall);
        BlockPos expected = new BlockPos(SitedSpread.scaled(SITE_X), 0, SitedSpread.scaled(SITE_Z));
        context.assertTrue(site.equals(Optional.of(expected)), "Wellinghall's site was not read from its structure set: " + site);
        if (MiddleEarthMapConfigs.MAP_ITERATION == 4)
            context.assertTrue(new ChunkPos(expected).equals(new ChunkPos(ITERATION_4_SITE_CHUNK_X, ITERATION_4_SITE_CHUNK_Z)), "the site chunk moved: " + new ChunkPos(expected));
        context.complete();
    }

    // templates hold no fluid ticks: the falling column is saved flowing, so it must still stand once placed
    @GameTest(maxTicks = SPRING_TICKS + 20)
    public void springRunsAfterPlacing(TestContext context) {
        StructureTemplate core = template(context, "lesser/core");
        BlockPos at = context.getAbsolutePos(new BlockPos(0, 1, 0)).add(0, 0, 64);
        ServerWorld world = context.getWorld();
        for (BlockPos p : BlockPos.iterate(at, at.add(core.getSize()))) world.getChunk(p);
        core.place(world, at, at, new StructurePlacementData(), Random.create(0), Block.NOTIFY_LISTENERS);
        List<StructureTemplate.StructureBlockInfo> water = blocks(core, Blocks.WATER);
        context.assertTrue(!water.isEmpty(), "the core holds no water");
        context.runAtTick(SPRING_TICKS, () -> {
            for (StructureTemplate.StructureBlockInfo info : water)
                context.assertTrue(world.getBlockState(at.add(info.pos())).isOf(Blocks.WATER), "the spring dried at " + info.pos());
            context.complete();
        });
    }

    private static <K> Map<K, Integer> tally(TestContext context, List<StructureProcessor> processors, BlockState input, Function<BlockState, K> key) {
        Map<K, Integer> seen = new HashMap<>();
        BlockPos origin = context.getAbsolutePos(BlockPos.ORIGIN);
        StructurePlacementData data = new StructurePlacementData();
        for (int i = 0; i < SAMPLES; i++) {
            BlockPos pos = origin.add(i % GRID, i / (GRID * GRID), (i / GRID) % GRID);
            StructureTemplate.StructureBlockInfo info = new StructureTemplate.StructureBlockInfo(pos, input, null);
            StructureTemplate.StructureBlockInfo out = info;
            for (StructureProcessor processor : processors) {
                out = processor.process(context.getWorld(), origin, origin, info, out, data);
                if (out == null) break;
            }
            seen.merge(key.apply(out == null ? Blocks.AIR.getDefaultState() : out.state()), 1, Integer::sum);
        }
        return seen;
    }

    private static void share(TestContext context, int count, double expected, String what) {
        double got = count / (double) SAMPLES;
        context.assertTrue(Math.abs(got - expected) <= SHARE_TOLERANCE, what + " share " + got + ", expected " + expected);
    }

    private static StructureTemplate template(TestContext context, String path) {
        Identifier id = MiddleEarth.id("ent_house/" + path);
        return context.getWorld().getStructureTemplateManager().getTemplate(id).orElseThrow(() -> new AssertionError("no template " + id));
    }

    private static List<StructureTemplate.StructureBlockInfo> blocks(StructureTemplate template, Block block) {
        return template.getInfosForBlock(BlockPos.ORIGIN, new StructurePlacementData(), block);
    }

    private static int sq(int v) {
        return v * v;
    }
}

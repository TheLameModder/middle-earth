package net.sevenstars.middleearth.test;

import com.mojang.datafixers.util.Pair;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.BlockState;
import net.minecraft.block.JigsawBlock;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.entry.RegistryEntryList;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.structure.JigsawJunction;
import net.minecraft.registry.Registries;
import net.minecraft.structure.PoolStructurePiece;
import net.minecraft.structure.StructurePiece;
import net.minecraft.structure.StructureStart;
import net.minecraft.structure.StructureTemplate;
import net.minecraft.structure.StructureTemplateManager;
import net.minecraft.structure.pool.StructurePool;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.gen.chunk.ChunkGenerator;
import net.minecraft.world.gen.noise.NoiseConfig;
import net.minecraft.world.gen.structure.Structure;
import net.sevenstars.middleearth.features.generation.caves.LongbeardMine;
import net.sevenstars.middleearth.features.generation.chunkgen.MiddleEarthChunkGenerator;
import net.sevenstars.middleearth.features.generation.chunkgen.map.MiddleEarthHeightMap;
import net.sevenstars.middleearth.features.generation.dimension.DimensionRegistryME;
import net.sevenstars.middleearth.features.generation.gen.structure.GroundBank;
import net.sevenstars.middleearth.features.generation.gen.structure.StructureBank;
import net.sevenstars.middleearth.features.generation.gen.structure.StructureFit;
import net.sevenstars.middleearth.features.generation.gen.structure.StructureGround;
import net.sevenstars.middleearth.features.generation.placement.SitedSpread;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.IntBinaryOperator;
import java.util.function.Predicate;

/**
 * Holds and halls dug into the ground meet it at their door: for a few planned starts of each, the ground in front of
 * the door is within one block of the door's floor, and the halls under the door stay under the ground. The door
 * floor is read here straight from the jigsaw blocks (the jigsaw's row when it is set in the floor, else the row under
 * it), not from StructureGround, so a wrong ground row there fails the test. Plans structure starts only (no blocks
 * are placed), found from fixed points in the test world. It searches thousands of blocks, so it runs only with
 * -Dmiddleearth.structureLevel=true; without it, suites skip it.
 * <p>
 * With -Dmiddleearth.structureBank=true, the same sites of each structure that sets its own bank are made up to the
 * surface stage (before any structure block is placed) and the ground round them is read: next to a bank no two
 * neighbouring columns differ by more than BANK_STEP beyond what the natural ground does there, and the bank's outer
 * edge, where it lies at least the bank's jitter ramp out from the pieces, runs straight for no more than STRAIGHT_TOE
 * blocks. Each site's numbers, the time to make its ground and the blocks on its banks go to structure_bank.txt. Run
 * it on a fresh world. -Dmiddleearth.structureBankBaseline=true reads the Longbeard sites without checking them, banks
 * set or not, so a run with the bank keys taken out gives the numbers to compare against.
 */
public class StructureLevelTests {
    private static final boolean RUN = Boolean.getBoolean("middleearth.structureLevel");
    private static final boolean BANK_RUN = Boolean.getBoolean("middleearth.structureBank");
    private static final boolean BANK_BASELINE = Boolean.getBoolean("middleearth.structureBankBaseline");
    // authored on the base map, so scaled to the world's map size
    private static final BlockPos NEAR_EREBOR = new BlockPos(SitedSpread.scaled(67296 + 1900), 100, SitedSpread.scaled(22656 + 1500));
    private static final int LOCATE_RADIUS = 40;
    private static final int LOCATE_BIOME_BLOCKS = 12800, LOCATE_BIOME_STEP = 64, BIOME_SEARCH_STEP = 64;
    // the next site is looked for this far from the first, each way
    private static final int SPREAD = 1200;
    private static final int SITES = 3;
    private static final int TOLERANCE = 1;
    // a hall below the door may show this many blocks where the hillside falls away
    private static final int EXPOSED_TOLERANCE = 2;
    // a door floor this far over the piece's bottom row stands over a foundation
    private static final int FOUNDATION = 1;
    private static final int BANK_STEP = 2;
    private static final int STRAIGHT_TOE = 12;
    // columns this close to a piece are left out of the step check: the pieces of one site stand on their own floors
    private static final int PIECE_GAP = 3;
    // a column counts as banked when it stands this far above the natural ground
    private static final int BANKED = 2;
    private static final int SURFACE_BLOCKS_LISTED = 6;
    // the Longbeard bank's reach (max_run 24 + jitter 4, + 1), so a baseline run reads the same ground
    private static final int LONGBEARD_REACH = 29;

    private record Dug(String structure, String home) {}

    private static final List<Dug> DUG_IN = List.of(
            new Dug("longbeards_hall", "lonely_mountain_taiga"),
            new Dug("longbeards_hold", "lonely_mountain_taiga"),
            new Dug("longbeards_deep", "lonely_mountain_taiga"),
            new Dug("woodland_realm_hall", "woodland_realm"));

    @GameTest(maxTicks = 400_000)
    public void entrancesMeetTheGround(TestContext context) {
        if (!RUN) {
            context.complete();
            return;
        }
        ServerWorld me = context.getWorld().getServer().getWorld(DimensionRegistryME.ME_WORLD_KEY);
        context.assertTrue(me != null, "no Middle-earth world");
        for (Dug dug : DUG_IN) {
            int sites = checkSites(context, me, dug);
            context.assertTrue(sites > 0, "no " + dug.structure() + " with a door found near its home biome");
        }
        context.complete();
    }

    private static int checkSites(TestContext context, ServerWorld me, Dug dug) {
        Identifier id = Identifier.of("middle-earth", dug.structure());
        return starts(context, me, dug, structure(context, me, id), start -> checkStart(context, me, id, start)).size();
    }

    private static RegistryEntry<Structure> structure(TestContext context, ServerWorld me, Identifier id) {
        RegistryEntry<Structure> structure = me.getRegistryManager().getOrThrow(RegistryKeys.STRUCTURE).getEntry(id).orElse(null);
        context.assertTrue(structure != null, "no structure " + id);
        return structure;
    }

    // up to SITES planned starts that keep() takes, found from the probes round the structure's home biome in turn
    private static List<StructureStart> starts(TestContext context, ServerWorld me, Dug dug, RegistryEntry<Structure> structure, Predicate<StructureStart> keep) {
        Pair<BlockPos, RegistryEntry<Biome>> home = me.locateBiome(biome -> biome.matchesId(Identifier.of("middle-earth", dug.home())),
                NEAR_EREBOR, LOCATE_BIOME_BLOCKS, LOCATE_BIOME_STEP, BIOME_SEARCH_STEP);
        context.assertTrue(home != null, "no " + dug.home() + " biome near Erebor");
        BlockPos origin = home.getFirst();
        List<BlockPos> probes = List.of(origin, origin.add(SPREAD, 0, 0), origin.add(-SPREAD, 0, 0), origin.add(0, 0, SPREAD), origin.add(0, 0, -SPREAD));
        Set<ChunkPos> seen = new HashSet<>();
        List<StructureStart> starts = new ArrayList<>();
        for (BlockPos probe : probes) {
            Pair<BlockPos, RegistryEntry<Structure>> found = me.getChunkManager().getChunkGenerator()
                    .locateStructure(me, RegistryEntryList.of(structure), probe, LOCATE_RADIUS, false);
            if (found == null) continue;
            ChunkPos chunk = new ChunkPos(found.getFirst());
            if (!seen.add(chunk)) continue;
            StructureStart start = me.getChunk(chunk.x, chunk.z, ChunkStatus.STRUCTURE_STARTS, true).getStructureStart(structure.value());
            if (start != null && start.hasChildren() && keep.test(start)) starts.add(start);
            if (starts.size() == SITES) break;
        }
        return starts;
    }

    @GameTest(maxTicks = 400_000)
    public void banksBlendIntoTheGround(TestContext context) throws IOException {
        if (!BANK_RUN && !BANK_BASELINE) {
            context.complete();
            return;
        }
        ServerWorld me = context.getWorld().getServer().getWorld(DimensionRegistryME.ME_WORLD_KEY);
        context.assertTrue(me != null, "no Middle-earth world");
        List<String> report = new ArrayList<>();
        for (Dug dug : DUG_IN) {
            Identifier id = Identifier.of("middle-earth", dug.structure());
            RegistryEntry<Structure> structure = structure(context, me, id);
            GroundBank own = StructureBank.of(structure.value());
            if (own == null && !(BANK_BASELINE && dug.structure().startsWith("longbeards_"))) continue;
            GroundBank bank = own == null ? GroundBank.DEFAULT : own;
            List<StructureStart> starts = starts(context, me, dug, structure, start -> true);
            context.assertTrue(!starts.isEmpty(), "no " + id + " found near its home biome");
            for (StructureStart start : starts) report.add(checkBank(context, me, id, start, bank));
        }
        Files.write(Path.of("structure_bank.txt").toAbsolutePath(), report);
        context.complete();
    }

    // the ground round a site, read at the surface stage: x and z run over the site's pieces and their banks
    private record SiteGround(BlockBox area, int[] surface, int[] natural, boolean[] wet, boolean[] piece, boolean[] nearPiece, String[] top) {
        int index(int x, int z) {
            return (x - area.getMinX()) * area.getBlockCountZ() + z - area.getMinZ();
        }

        boolean banked(int i) {
            return !piece[i] && !wet[i] && surface[i] - natural[i] >= BANKED;
        }
    }

    private static String checkBank(TestContext context, ServerWorld me, Identifier id, StructureStart start, GroundBank bank) {
        List<BlockBox> pieces = new ArrayList<>();
        for (StructurePiece piece : start.getChildren()) {
            if (piece instanceof PoolStructurePiece pool && pool.getPoolElement().getProjection() == StructurePool.Projection.RIGID
                    && !LongbeardMine.isMineElement(pool.getPoolElement())) pieces.add(piece.getBoundingBox());
        }
        context.assertTrue(!pieces.isEmpty(), id + " at " + start.getPos() + " has no surface pieces");
        // read as far out as the widest bank checked, so a baseline run covers the same ground
        long began = System.nanoTime();
        SiteGround ground = readGround(me, pieces, BlockBox.encompass(pieces).orElseThrow().expand(Math.max(bank.reach(), LONGBEARD_REACH)));
        long millis = (System.nanoTime() - began) / 1_000_000;
        List<String> steps = steps(ground);
        int toe = longestStraightToe(ground, pieces, Math.max(1, Math.round(bank.jitterRamp())));
        BlockBox box = start.getBoundingBox();
        int boxChunks = ((box.getMaxX() >> 4) - (box.getMinX() >> 4) + 1) * ((box.getMaxZ() >> 4) - (box.getMinZ() >> 4) + 1);
        String line = id + " start " + start.getPos().x + " " + start.getPos().z + " box chunks " + boxChunks + " ground ms " + millis
                + " banked " + bankedCount(ground) + " steps over " + BANK_STEP + " " + steps.size() + " straight toe " + toe + " surface " + surfaceBlocks(ground);
        if (BANK_BASELINE) return line;
        context.assertTrue(steps.isEmpty(), line + ": " + steps.subList(0, Math.min(10, steps.size())));
        context.assertTrue(toe <= STRAIGHT_TOE, line);
        return line;
    }

    private static SiteGround readGround(ServerWorld me, List<BlockBox> pieces, BlockBox area) {
        int size = area.getBlockCountX() * area.getBlockCountZ();
        SiteGround ground = new SiteGround(area, new int[size], new int[size], new boolean[size], new boolean[size], new boolean[size], new String[size]);
        Map<Long, Chunk> chunks = new HashMap<>();
        BlockPos.Mutable pos = new BlockPos.Mutable();
        for (int x = area.getMinX(); x <= area.getMaxX(); x++) {
            for (int z = area.getMinZ(); z <= area.getMaxZ(); z++) {
                int i = ground.index(x, z);
                Chunk chunk = chunks.computeIfAbsent(ChunkPos.toLong(x >> 4, z >> 4), key -> me.getChunk(ChunkPos.getPackedX(key), ChunkPos.getPackedZ(key), ChunkStatus.SURFACE, true));
                int y = chunk.getTopYInclusive();
                BlockState state = chunk.getBlockState(pos.set(x, y, z));
                while (y > chunk.getBottomY() && state.getFluidState().isEmpty() && !state.isSolidBlock(chunk, pos)) state = chunk.getBlockState(pos.set(x, --y, z));
                ground.surface()[i] = y;
                ground.wet()[i] = !state.getFluidState().isEmpty();
                ground.top()[i] = Registries.BLOCK.getId(state.getBlock()).toString();
                ground.natural()[i] = (int) (MiddleEarthChunkGenerator.DIRT_HEIGHT + MiddleEarthHeightMap.getHeight(x, z));
                for (BlockBox piece : pieces) {
                    if (x >= piece.getMinX() && x <= piece.getMaxX() && z >= piece.getMinZ() && z <= piece.getMaxZ()) ground.piece()[i] = true;
                    if (x >= piece.getMinX() - PIECE_GAP && x <= piece.getMaxX() + PIECE_GAP && z >= piece.getMinZ() - PIECE_GAP && z <= piece.getMaxZ() + PIECE_GAP) ground.nearPiece()[i] = true;
                }
            }
        }
        return ground;
    }

    // neighbouring columns by a bank that differ by more than BANK_STEP beyond the natural ground's own step there
    private static List<String> steps(SiteGround ground) {
        List<String> steps = new ArrayList<>();
        BlockBox area = ground.area();
        for (int x = area.getMinX(); x < area.getMaxX(); x++) {
            for (int z = area.getMinZ(); z < area.getMaxZ(); z++) {
                int i = ground.index(x, z);
                for (int j : new int[]{ground.index(x + 1, z), ground.index(x, z + 1)}) {
                    if (ground.nearPiece()[i] || ground.nearPiece()[j] || ground.wet()[i] || ground.wet()[j]) continue;
                    if (!ground.banked(i) && !ground.banked(j)) continue;
                    int step = Math.abs(ground.surface()[i] - ground.surface()[j]);
                    int natural = Math.abs(ground.natural()[i] - ground.natural()[j]);
                    if (step > Math.max(BANK_STEP, natural + 1)) steps.add(x + " " + z + " step " + step + " natural " + natural);
                }
            }
        }
        return steps;
    }

    private static int bankedCount(SiteGround ground) {
        int count = 0;
        for (int i = 0; i < ground.surface().length; i++) if (ground.banked(i)) count++;
        return count;
    }

    // the longest run of rows (or columns) whose outermost banked column, at least `out` from every piece, lies on one line
    private static int longestStraightToe(SiteGround ground, List<BlockBox> pieces, int out) {
        BlockBox area = ground.area();
        int longest = 0;
        for (int side = 0; side < 4; side++) {
            boolean alongZ = side < 2, fromLow = side % 2 == 0;
            int rows = alongZ ? area.getBlockCountZ() : area.getBlockCountX();
            int span = alongZ ? area.getBlockCountX() : area.getBlockCountZ();
            int run = 0, last = Integer.MIN_VALUE;
            for (int row = 0; row < rows; row++) {
                int edge = Integer.MIN_VALUE;
                for (int k = 0; k < span && edge == Integer.MIN_VALUE; k++) {
                    int step = fromLow ? k : span - 1 - k;
                    int x = area.getMinX() + (alongZ ? step : row), z = area.getMinZ() + (alongZ ? row : step);
                    if (ground.banked(ground.index(x, z)) && clearOf(pieces, x, z, out)) edge = step;
                }
                run = edge != Integer.MIN_VALUE && edge == last ? run + 1 : edge == Integer.MIN_VALUE ? 0 : 1;
                last = edge;
                longest = Math.max(longest, run);
            }
        }
        return longest;
    }

    private static boolean clearOf(List<BlockBox> pieces, int x, int z, int out) {
        for (BlockBox piece : pieces) {
            if (x >= piece.getMinX() - out && x <= piece.getMaxX() + out && z >= piece.getMinZ() - out && z <= piece.getMaxZ() + out) return false;
        }
        return true;
    }

    // the commonest top blocks on the banks
    private static String surfaceBlocks(SiteGround ground) {
        Map<String, Integer> counts = new TreeMap<>();
        for (int i = 0; i < ground.top().length; i++) if (ground.banked(i)) counts.merge(ground.top()[i], 1, Integer::sum);
        return counts.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(SURFACE_BLOCKS_LISTED).toList().toString();
    }

    // true when the start had a door to check
    private static boolean checkStart(TestContext context, ServerWorld me, Identifier id, StructureStart start) {
        ChunkGenerator generator = me.getChunkManager().getChunkGenerator();
        NoiseConfig noise = me.getChunkManager().getNoiseConfig();
        StructureTemplateManager templates = me.getServer().getStructureTemplateManager();
        IntBinaryOperator ground = (x, z) -> generator.getHeight(x, z, Heightmap.Type.OCEAN_FLOOR_WG, me, noise) - 1;
        StructureFit.Fit fit = StructureFit.of(id);
        String anchor = fit == null ? "" : fit.anchor();
        boolean checked = false;
        for (StructureGround.Building building : StructureGround.buildings(start.getChildren())) {
            for (PoolStructurePiece piece : building.pieces()) {
                boolean anchored = !anchor.isEmpty() && start.getChildren().getFirst() == piece;
                StructureTemplate.JigsawBlockInfo door = anchored ? named(piece, templates, anchor) : streetDoor(piece, templates);
                if (door == null) continue;
                BlockPos at = door.info().pos();
                Direction facing = JigsawBlock.getFacing(door.info().state());
                boolean inFloor = facing.getAxis().isVertical();
                int floor = inFloor ? at.getY() : at.getY() - 1;
                if (!anchored && (floor - piece.getBoundingBox().getMinY() < FOUNDATION || StructureGround.pinned(piece))) continue;
                Direction out = inFloor ? JigsawBlock.getRotation(door.info().state()) : facing;
                int offset = StructureGround.frontOffset(ground, at.getX(), at.getZ(), out, floor);
                context.assertTrue(Math.abs(offset) <= TOLERANCE, id + " door at " + at + " is " + offset + " off the ground in front of it");
                int planned = anchored ? StructureGround.anchorGroundY(piece, templates, anchor) : StructureGround.groundY(piece, templates);
                context.assertEquals(floor, planned, id + " ground row of the piece with the door at " + at);
                buried(context, ground, id, building, piece, floor);
                checked = true;
            }
        }
        return checked;
    }

    // the halls under a door stay under the ground
    private static void buried(TestContext context, IntBinaryOperator ground, Identifier id, StructureGround.Building building, PoolStructurePiece door, int floor) {
        List<String> exposed = new ArrayList<>();
        for (PoolStructurePiece piece : building.pieces()) {
            BlockBox box = piece.getBoundingBox();
            if (piece == door || box.getMaxY() >= floor) continue;
            int top = ground.applyAsInt(box.getCenter().getX(), box.getCenter().getZ());
            if (box.getMaxY() > top + EXPOSED_TOLERANCE) exposed.add(piece.getPoolElement() + " at " + box.getCenter() + " top " + box.getMaxY() + " ground " + top);
        }
        context.assertTrue(exposed.isEmpty(), id + " door floor " + floor + ": " + exposed.size() + " halls under it poke more than " + EXPOSED_TOLERANCE + " out of the ground: " + exposed);
    }

    private static List<StructureTemplate.JigsawBlockInfo> jigsaws(PoolStructurePiece piece, StructureTemplateManager templates) {
        return piece.getPoolElement().getStructureBlockInfos(templates, piece.getPos(), piece.getRotation(), Random.create(0));
    }

    private static StructureTemplate.JigsawBlockInfo named(PoolStructurePiece piece, StructureTemplateManager templates, String name) {
        for (StructureTemplate.JigsawBlockInfo info : jigsaws(piece, templates)) if (info.name().toString().equals(name)) return info;
        return null;
    }

    // the lowest horizontal jigsaw whose front cell is a junction to a terrain-following piece
    private static StructureTemplate.JigsawBlockInfo streetDoor(PoolStructurePiece piece, StructureTemplateManager templates) {
        StructureTemplate.JigsawBlockInfo lowest = null;
        for (JigsawJunction junction : piece.getJunctions()) {
            if (junction.getDestProjection() != StructurePool.Projection.TERRAIN_MATCHING) continue;
            for (StructureTemplate.JigsawBlockInfo info : jigsaws(piece, templates)) {
                Direction facing = JigsawBlock.getFacing(info.info().state());
                if (facing.getAxis().isVertical()) continue;
                BlockPos front = info.info().pos().offset(facing);
                if (front.getX() != junction.getSourceX() || front.getZ() != junction.getSourceZ()) continue;
                if (lowest == null || info.info().pos().getY() < lowest.info().pos().getY()) lowest = info;
            }
        }
        return lowest;
    }
}

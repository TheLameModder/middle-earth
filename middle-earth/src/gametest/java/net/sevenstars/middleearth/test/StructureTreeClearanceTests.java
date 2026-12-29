package net.sevenstars.middleearth.test;

import com.mojang.datafixers.util.Pair;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LeavesBlock;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.entry.RegistryEntryList;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.structure.PoolStructurePiece;
import net.minecraft.structure.StructurePiece;
import net.minecraft.structure.StructurePlacementData;
import net.minecraft.structure.StructureStart;
import net.minecraft.structure.StructureTemplate;
import net.minecraft.structure.pool.SinglePoolElement;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.Heightmap;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.WorldChunk;
import net.minecraft.world.gen.structure.Structure;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME;
import net.sevenstars.middleearth.features.generation.dimension.DimensionRegistryME;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.parts.TreeParts;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.procedural.ForestAge;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Worldgen trees stay off structures: around one structure of each kind (a Dale village, an Old Cardolan ruin and a
 * Fangorn Ent house), generated through the real chunk path, no tree's trunk base lies within ForestAge's margin of a
 * piece. A trunk base is a log on soil whose connected logs touch leaves a tree grew (not persistent), which tells a
 * tree from a structure's own posts and beams. Each case also needs a tree grown nearby, so an empty area can't pass.
 */
public class StructureTreeClearanceTests {
    private static final int LOCATE_STEP_HEIGHT = 512;
    // where each biome search starts, how far it reaches and its step; the map is fixed, so these hold for any seed.
    // Dale and Fangorn start where earlier runs found them
    private static final Search NEAR_CENTRE = new Search(new BlockPos(48000, 100, 36000), 30000, 128);
    private static final Search NEAR_DALE = new Search(new BlockPos(125476, 100, 47164), 20000, 128);
    private static final Search NEAR_FANGORN = new Search(new BlockPos(97264, 100, 84304), 5000, 128);
    private static final int LOCATE_RADIUS = 100;        // chunks
    private static final int AREA_MARGIN = 32;           // blocks scanned past the pieces
    private static final int MAX_AREA_CHUNKS = 14;       // per side, so a sprawling village stays a bounded run
    private static final int NEAR = 10;                  // trunk bases this close to a piece are logged as near
    private static final int TREE_SEARCH = 600;          // logs walked from a base looking for its leaves
    private static final int SOIL_DEPTH = 48;            // blocks below the surface searched for trunk bases

    @GameTest(maxTicks = 200_000)
    public void treesStayOffDaleVillage(TestContext context) {
        check(context, NEAR_DALE, BiomeKeyRegistryME.DALE, ForestAge.STRUCTURE_MARGIN, "dale_village", "dale_keep");
    }

    @GameTest(maxTicks = 200_000)
    public void treesStayOffCardolanRuins(TestContext context) {
        check(context, NEAR_CENTRE, BiomeKeyRegistryME.OLD_CARDOLAN, ForestAge.STRUCTURE_MARGIN, "granite_ruin", "limestone_ruin");
    }

    // the Ent houses stand in full-grown forest that comes right up to their edges (allows_worldgen_trees), never into them
    @GameTest(maxTicks = 200_000)
    public void entHousesKeepTreesAtTheirEdges(TestContext context) {
        ServerWorld me = context.getWorld().getServer().getWorld(DimensionRegistryME.ME_WORLD_KEY);
        context.assertTrue(me != null, "no Middle-earth world");
        Registry<Structure> structures = me.getRegistryManager().getOrThrow(RegistryKeys.STRUCTURE);
        context.assertTrue(tagged(structures, "ent_house"), "ent_house allows worldgen trees");
        context.assertTrue(!tagged(structures, "dale_village"), "dale_village keeps worldgen trees off");
        check(context, NEAR_FANGORN, BiomeKeyRegistryME.FANGORN, 0, "ent_house");
    }

    // how far above the house's floor (its core piece's bottom layer) the moss walk, jars and tables reach: the cores walk
    // on layer 1, the tables stand on layers 1-2, the jars on layer 1; the beech canopies hang from layer 6 up
    private static final int FLOOR_REACH = 4;
    private static final String CORE_SUFFIX = "/core";

    // {at floor height, higher up}: tree wood inside a piece box that its template didn't place. A crown from the edge may
    // still lean over the open top or into the canopy, so only floor-height wood fails the test
    private static int[] grownWoodInPieces(ServerWorld me, StructureStart start, int floor) {
        int[] wood = new int[2];
        for (StructurePiece piece : start.getChildren()) {
            BlockBox box = piece.getBoundingBox();
            for (BlockPos pos : BlockPos.iterate(box.getMinX(), box.getMinY(), box.getMinZ(), box.getMaxX(), box.getMaxY(), box.getMaxZ())) {
                if (!TreeParts.isTreeWood(me.getBlockState(pos)) || templateWood(me, start, pos)) continue;
                wood[pos.getY() - floor <= FLOOR_REACH ? 0 : 1]++;
            }
        }
        return wood;
    }

    // the bottom layer of the piece whose template is a lesser/ or great/core, or MIN_VALUE when there is none
    private static int coreFloor(StructureStart start) {
        for (StructurePiece piece : start.getChildren()) {
            if (piece instanceof PoolStructurePiece pool && pool.getPoolElement() instanceof SinglePoolElement element
                    && element.location.left().map(id -> id.getPath().endsWith(CORE_SUFFIX)).orElse(false)) return piece.getBoundingBox().getMinY();
        }
        return Integer.MIN_VALUE;
    }

    private static boolean tagged(Registry<Structure> structures, String id) {
        return structures.getEntry(Identifier.of(MiddleEarth.MOD_ID, id)).map(entry -> entry.isIn(ForestAge.ALLOWS_WORLDGEN_TREES)).orElse(false);
    }

    private record Search(BlockPos from, int radius, int step) {}

    // margin: how far past a piece a trunk base counts as on it; 0 for a structure the forest may grow right up to
    private static void check(TestContext context, Search search, RegistryKey<Biome> biome, int margin, String... ids) {
        long started = System.nanoTime();
        ServerWorld me = context.getWorld().getServer().getWorld(DimensionRegistryME.ME_WORLD_KEY);
        context.assertTrue(me != null, "no Middle-earth world");
        // the biome's nearest column to the search start, by a fixed spiral over the biome source, then its nearest structure
        Pair<BlockPos, RegistryEntry<Biome>> spot = me.locateBiome(b -> b.matchesKey(biome), search.from(), search.radius(), search.step(), LOCATE_STEP_HEIGHT);
        context.assertTrue(spot != null, "no " + biome.getValue() + " within " + search.radius() + " blocks of " + search.from().toShortString());
        BlockPos near = spot.getFirst();
        Found found = locate(me, near, ids);
        context.assertTrue(found != null, "none of " + String.join(", ", ids) + " within " + LOCATE_RADIUS + " chunks of " + near.toShortString());
        StructureStart start = found.start();
        List<BlockBox> boxes = new ArrayList<>();
        for (StructurePiece piece : start.getChildren()) boxes.add(piece.getBoundingBox());
        BlockBox area = area(boxes);
        int trees = 0, near10 = 0;
        List<String> inside = new ArrayList<>();
        for (int cx = area.getMinX() >> 4; cx <= area.getMaxX() >> 4; cx++)
            for (int cz = area.getMinZ() >> 4; cz <= area.getMaxZ() >> 4; cz++) {
                WorldChunk chunk = me.getChunk(cx, cz);
                for (BlockPos base : trunkBases(me, chunk)) {
                    if (templateWood(me, start, base)) continue;
                    trees++;
                    BlockBox hit = closest(boxes, base, margin);
                    if (hit != null) inside.add(base.toShortString() + " " + Registries.BLOCK.getId(me.getBlockState(base).getBlock()) + " in " + hit);
                    else if (closest(boxes, base, NEAR) != null) near10++;
                }
            }
        MiddleEarth.LOGGER.logInfoMsg("[tree clearance] " + found.id() + (found.id().equals(ids[0]) ? "" : " (fallback: no " + ids[0] + " found)") + " at " + start.getPos() + ": " + boxes.size()
                + " pieces, " + trees + " trunk bases grown in " + area + ", " + near10 + " within " + NEAR + " blocks of a piece, "
                + inside.size() + " inside the " + margin + "-block margin, " + (System.nanoTime() - started) / 1_000_000 + " ms");
        context.assertTrue(inside.isEmpty(), inside.size() + " trees stand on or within " + margin + " blocks of structure pieces: " + inside);
        context.assertTrue(trees > inside.size(), "no tree grew around " + start.getPos() + ", so nothing was tested");
        // where the forest may come right up to the pieces, some of it must, and none of its wood may stand in them
        if (margin == 0) {
            context.assertTrue(near10 > 0, "no tree grew within " + NEAR + " blocks of " + start.getPos());
            int floor = coreFloor(start);
            context.assertTrue(floor != Integer.MIN_VALUE, found.id() + " has no core piece to measure its floor from");
            int[] wood = grownWoodInPieces(me, start, floor);
            MiddleEarth.LOGGER.logInfoMsg("[tree clearance] " + found.id() + ": " + wood[0] + " grown wood blocks within " + FLOOR_REACH
                    + " of the floor inside its pieces, " + wood[1] + " higher up (crowns reaching over from the edge)");
            context.assertTrue(wood[0] == 0, wood[0] + " grown tree wood blocks stand at floor height inside " + found.id() + "'s pieces");
        }
        context.complete();
    }

    private record Found(String id, StructureStart start) {}

    private static Found locate(ServerWorld me, BlockPos near, String... ids) {
        for (String id : ids) {
            RegistryEntry<Structure> entry = me.getRegistryManager().getOrThrow(RegistryKeys.STRUCTURE)
                    .getEntry(Identifier.of(MiddleEarth.MOD_ID, id)).orElse(null);
            if (entry == null) continue;
            Pair<BlockPos, RegistryEntry<Structure>> found = me.getChunkManager().getChunkGenerator()
                    .locateStructure(me, RegistryEntryList.of(entry), near, LOCATE_RADIUS, false);
            if (found == null) continue;
            BlockPos pos = found.getFirst();
            StructureStart start = me.getChunk(pos.getX() >> 4, pos.getZ() >> 4, ChunkStatus.STRUCTURE_STARTS, true).getStructureStart(entry.value());
            if (start != null && start.hasChildren()) return new Found(id, start);
        }
        return null;
    }

    // the pieces' reach plus a margin of ground, capped so one test stays a few hundred chunks at most
    private static BlockBox area(List<BlockBox> boxes) {
        BlockBox all = BlockBox.encompass(boxes).orElseThrow().expand(AREA_MARGIN);
        int cx = all.getCenter().getX(), cz = all.getCenter().getZ(), half = MAX_AREA_CHUNKS * 8;
        return new BlockBox(Math.max(all.getMinX(), cx - half), all.getMinY(), Math.max(all.getMinZ(), cz - half),
                Math.min(all.getMaxX(), cx + half - 1), all.getMaxY(), Math.min(all.getMaxZ(), cz + half - 1));
    }

    // a structure's own trees are saved with unpersistent leaves, so they read as grown; skip wood the piece's template
    // placed, including a jigsaw that turns into that wood once the piece is placed
    private static boolean templateWood(ServerWorld me, StructureStart start, BlockPos base) {
        Block block = me.getBlockState(base).getBlock();
        String id = Registries.BLOCK.getId(block).toString();
        for (StructurePiece piece : start.getChildren()) {
            if (!(piece instanceof PoolStructurePiece pool) || !piece.getBoundingBox().contains(base)
                    || !(pool.getPoolElement() instanceof SinglePoolElement element) || element.location.left().isEmpty()) continue;
            StructureTemplate template = me.getStructureTemplateManager().getTemplate(element.location.left().get()).orElse(null);
            if (template == null) continue;
            StructurePlacementData placement = new StructurePlacementData().setRotation(pool.getRotation());
            for (StructureTemplate.StructureBlockInfo info : template.getInfosForBlock(pool.getPos(), placement, block))
                if (info.pos().equals(base)) return true;
            for (StructureTemplate.StructureBlockInfo info : template.getInfosForBlock(pool.getPos(), placement, Blocks.JIGSAW))
                if (info.pos().equals(base) && id.equals(finalBlock(info))) return true;
        }
        return false;
    }

    // the block id a jigsaw leaves behind, without its properties
    private static String finalBlock(StructureTemplate.StructureBlockInfo jigsaw) {
        if (jigsaw.nbt() == null) return "";
        String state = jigsaw.nbt().getString("final_state", "");
        int properties = state.indexOf('[');
        return properties < 0 ? state : state.substring(0, properties);
    }

    private static BlockBox closest(List<BlockBox> boxes, BlockPos pos, int margin) {
        for (BlockBox box : boxes) if (box.expand(margin).contains(pos)) return box;
        return null;
    }

    // logs standing on soil, near the surface, whose connected logs carry leaves a tree grew
    private static List<BlockPos> trunkBases(ServerWorld me, WorldChunk chunk) {
        List<BlockPos> bases = new ArrayList<>();
        BlockPos.Mutable pos = new BlockPos.Mutable();
        int x0 = chunk.getPos().getStartX(), z0 = chunk.getPos().getStartZ();
        for (int dx = 0; dx < 16; dx++)
            for (int dz = 0; dz < 16; dz++) {
                int top = chunk.sampleHeightmap(Heightmap.Type.WORLD_SURFACE, dx, dz);
                for (int y = top; y > top - SOIL_DEPTH; y--) {
                    pos.set(x0 + dx, y, z0 + dz);
                    if (!me.getBlockState(pos).isIn(BlockTags.LOGS)) continue;
                    BlockState below = me.getBlockState(pos.down());
                    if ((below.isIn(BlockTags.DIRT) || below.isIn(BlockTags.SAND)) && grownTree(me, pos.toImmutable())) bases.add(pos.toImmutable());
                }
            }
        return bases;
    }

    private static boolean grownTree(ServerWorld me, BlockPos base) {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(base);
        seen.add(base);
        while (!queue.isEmpty() && seen.size() < TREE_SEARCH) {
            BlockPos log = queue.poll();
            for (Direction side : Direction.values()) {
                BlockState next = me.getBlockState(log.offset(side));
                if (next.getBlock() instanceof LeavesBlock && next.contains(LeavesBlock.PERSISTENT) && !next.get(LeavesBlock.PERSISTENT)) return true;
            }
            for (BlockPos n : BlockPos.iterate(log.add(-1, -1, -1), log.add(1, 1, 1))) {
                if (n.getY() < base.getY() || seen.contains(n) || !me.getBlockState(n).isIn(BlockTags.LOGS)) continue;
                BlockPos found = n.toImmutable();
                seen.add(found);
                queue.add(found);
            }
        }
        return false;
    }
}

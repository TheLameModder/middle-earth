package net.sevenstars.middleearth.test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.structure.PoolStructurePiece;
import net.minecraft.structure.StructurePiece;
import net.minecraft.test.TestContext;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.gen.chunk.placement.StructurePlacementCalculator;
import net.minecraft.world.gen.structure.JigsawStructure;
import net.minecraft.world.gen.structure.Structure;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.generation.placement.SitedJigsaw;
import net.sevenstars.middleearth.features.generation.placement.SitedSpread;

import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

/** The shared sited placement and jigsaw type: a site gives exactly one start on the whole map and every region points
 * to it (which is what /locate asks), a region box holds starts in, bad settings are refused, and a sited jigsaw turns
 * its start piece the way it is told while every other jigsaw rolls its turn as vanilla does. */
public class SitedStructureTests {
    private static final int SITE_X = 11136, SITE_Z = 17680;
    private static final int MAP_REGIONS = 2000;      // regions each way swept for the one start
    private static final int SWEEP_STEP = 7;
    private static final int NEAR = 8;                 // chunks round the site checked one by one
    private static final int FAR_REGIONS = 150;        // beyond /locate's 100-region search, were it a plain spread
    private static final int ROLLS = 16;
    private static final String JIGSAW = "{\"start_pool\":\"minecraft:village/plains/town_centers\",\"size\":1,\"max_distance_from_center\":80,"
            + "\"use_expansion_hack\":true,\"start_height\":{\"absolute\":80},"
            + "\"biomes\":\"#minecraft:is_overworld\",\"step\":\"surface_structures\",\"spawn_overrides\":{},\"terrain_adaptation\":\"none\"";

    @GameTest
    public void siteGivesOneStartOnTheWholeMap(TestContext context) {
        SitedSpread placement = spread(context, "{\"salt\":1,\"site\":{\"x\":" + SITE_X + ",\"z\":" + SITE_Z + "}}");
        ChunkPos site = new ChunkPos(new BlockPos(SitedSpread.scaled(SITE_X), 0, SitedSpread.scaled(SITE_Z)));
        long seed = context.getWorld().getSeed();
        for (int rx = -MAP_REGIONS; rx <= MAP_REGIONS; rx += SWEEP_STEP)
            for (int rz = -MAP_REGIONS; rz <= MAP_REGIONS; rz += SWEEP_STEP)
                context.assertTrue(placement.getStartChunk(seed, rx, rz).equals(site), "region " + rx + "," + rz + " points away from the site");
        StructurePlacementCalculator calculator = calculator(context);
        int starts = 0;
        for (int dx = -NEAR; dx <= NEAR; dx++)
            for (int dz = -NEAR; dz <= NEAR; dz++)
                if (placement.shouldGenerate(calculator, site.x + dx, site.z + dz)) {
                    context.assertTrue(dx == 0 && dz == 0, "a chunk beside the site started");
                    starts++;
                }
        context.assertTrue(starts == 1, "the site chunk did not start");
        context.complete();
    }

    // /locate walks the regions round the player asking each for its start chunk; from far off the first one asked answers
    @GameTest
    public void locateReachesTheSiteFromFarAway(TestContext context) {
        SitedSpread placement = spread(context, "{\"salt\":1,\"site\":{\"x\":" + SITE_X + ",\"z\":" + SITE_Z + "}}");
        ChunkPos site = new ChunkPos(new BlockPos(SitedSpread.scaled(SITE_X), 0, SitedSpread.scaled(SITE_Z)));
        ChunkPos far = new ChunkPos(site.x + FAR_REGIONS * 2, site.z - FAR_REGIONS * 3);
        context.assertTrue(placement.getStartChunk(context.getWorld().getSeed(), far.x, far.z).equals(site), "a far region does not lead to the site");
        context.complete();
    }

    @GameTest
    public void regionNeverStartsOutsideItsBox(TestContext context) {
        SitedSpread placement = spread(context, "{\"salt\":7,\"spacing\":4,\"separation\":1,\"region\":{\"min_x\":0,\"max_x\":400,\"min_z\":0,\"max_z\":400}}");
        StructurePlacementCalculator calculator = calculator(context);
        int inside = 0;
        int box = SitedSpread.scaled(400) >> 4;
        for (int x = -box; x <= 2 * box; x++)
            for (int z = -box; z <= 2 * box; z++) {
                if (!placement.shouldGenerate(calculator, x, z)) continue;
                context.assertTrue(x >= 0 && x <= box && z >= 0 && z <= box, "a start at chunk " + x + "," + z + " fell outside the box");
                inside++;
            }
        context.assertTrue(inside > 0, "no start fell in the box");
        context.complete();
    }

    @GameTest
    public void badSitesAreRefused(TestContext context) {
        context.assertTrue(parseSpread(context, "{\"salt\":1,\"site\":{\"x\":0,\"z\":0},\"region\":{\"min_x\":0,\"max_x\":9,\"min_z\":0,\"max_z\":9}}").isEmpty(), "site and region together were accepted");
        context.assertTrue(parseSpread(context, "{\"salt\":1,\"spacing\":8,\"separation\":2,\"site\":{\"x\":0,\"z\":0}}").isEmpty(), "a site with a spread was accepted");
        SitedSpread kept = spread(context, "{\"salt\":3,\"site\":{\"x\":12,\"z\":34}}");
        var ops = context.getWorld().getRegistryManager().getOps(JsonOps.INSTANCE);
        SitedSpread again = SitedSpread.CODEC.codec().parse(ops, SitedSpread.CODEC.codec().encodeStart(ops, kept).getOrThrow()).getOrThrow();
        context.assertTrue(again.site().equals(kept.site()) && again.getSpacing() == 1 && again.getSeparation() == 0, "a site did not survive its codec");
        context.complete();
    }

    @GameTest
    public void himringFindsItsSiteFromItsSet(TestContext context) {
        ServerWorld world = context.getWorld();
        Structure himring = world.getRegistryManager().getOrThrow(RegistryKeys.STRUCTURE).get(MiddleEarth.id("himring_fortress"));
        context.assertTrue(himring != null, "the Himring structure is not registered");
        Optional<BlockPos> site = SitedSpread.site(structureContext(world, new ChunkPos(0, 0)), himring);
        context.assertTrue(site.equals(Optional.of(new BlockPos(SitedSpread.scaled(SITE_X), 0, SitedSpread.scaled(SITE_Z)))), "Himring's site was not read from its structure set");
        context.complete();
    }

    @GameTest
    public void sitedJigsawKeepsItsRotation(TestContext context) {
        ServerWorld world = context.getWorld();
        SitedJigsaw fixed = parse(context, SitedJigsaw.CODEC.codec(), JIGSAW + ",\"rotation\":\"clockwise_90\"}");
        for (int i = 0; i < ROLLS; i++) {
            BlockRotation turn = startRotation(fixed, structureContext(world, new ChunkPos(i * 11, -i * 7)));
            context.assertTrue(turn == BlockRotation.CLOCKWISE_90, "a fixed rotation was ignored: " + turn);
        }
        context.complete();
    }

    // with no rotation set, the same chunk turns exactly as plain minecraft:jigsaw does, and turns vary between chunks
    @GameTest
    public void otherJigsawsRollAsVanilla(TestContext context) {
        ServerWorld world = context.getWorld();
        SitedJigsaw sited = parse(context, SitedJigsaw.CODEC.codec(), JIGSAW + "}");
        JigsawStructure plain = parse(context, JigsawStructure.CODEC.codec(), JIGSAW + "}");
        Set<BlockRotation> seen = EnumSet.noneOf(BlockRotation.class);
        for (int i = 0; i < ROLLS; i++) {
            ChunkPos chunk = new ChunkPos(i * 11, -i * 7);
            BlockRotation a = startRotation(sited, structureContext(world, chunk)), b = startRotation(plain, structureContext(world, chunk));
            context.assertTrue(a == b, "a sited jigsaw without a rotation turned unlike vanilla at " + chunk);
            seen.add(b);
        }
        context.assertTrue(seen.size() > 1, "vanilla jigsaw turns stopped varying");
        context.complete();
    }

    private static BlockRotation startRotation(Structure structure, Structure.Context context) {
        Structure.StructurePosition position = structure.getValidStructurePosition(context).orElseThrow();
        StructurePiece first = position.generate().toList().pieces().getFirst();
        return ((PoolStructurePiece) first).getRotation();
    }

    static Structure.Context structureContext(ServerWorld world, ChunkPos chunk) {
        var generator = world.getChunkManager().getChunkGenerator();
        return new Structure.Context(world.getRegistryManager(), generator, generator.getBiomeSource(), world.getChunkManager().getNoiseConfig(),
                world.getStructureTemplateManager(), world.getSeed(), chunk, world, biome -> true);
    }

    private static StructurePlacementCalculator calculator(TestContext context) {
        return context.getWorld().getChunkManager().getStructurePlacementCalculator();
    }

    private static SitedSpread spread(TestContext context, String json) {
        return parseSpread(context, json).orElseThrow(() -> new AssertionError("refused: " + json));
    }

    private static Optional<SitedSpread> parseSpread(TestContext context, String json) {
        return SitedSpread.CODEC.codec().parse(context.getWorld().getRegistryManager().getOps(JsonOps.INSTANCE), JsonParser.parseString(json)).result();
    }

    private static <T> T parse(TestContext context, com.mojang.serialization.Codec<T> codec, String json) {
        JsonObject object = JsonParser.parseString(json).getAsJsonObject();
        return codec.parse(context.getWorld().getRegistryManager().getOps(JsonOps.INSTANCE), object).getOrThrow();
    }
}

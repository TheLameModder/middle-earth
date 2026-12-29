package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.structure.PoolStructurePiece;
import net.minecraft.structure.StructureContext;
import net.minecraft.structure.StructurePiece;
import net.minecraft.structure.StructureSet;
import net.minecraft.structure.StructureStart;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.gen.chunk.ChunkGenerator;
import net.minecraft.world.gen.chunk.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.gen.structure.Structure;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.generation.dimension.DimensionRegistryME;
import net.sevenstars.middleearth.features.generation.gen.structure.StructureFit;
import net.sevenstars.middleearth.features.generation.gen.structure.StructureGround;
import net.sevenstars.middleearth.features.generation.placement.SitedSpread;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Dumps the planned pieces of dwarf-mine and Longbeard fortress starts, every piece's saved NBT in order, so a mine
 * refactor can be shown to plan the very same mines (diff two dumps). Run only when asked
 * (-Dmiddleearth.mineDump=true, label -Dmiddleearth.dumpLabel); other runs pass over it. Starts are found by walking
 * the structure sets' regions outward from the middle of the Misty Mountains; each is planned exactly as worldgen
 * plans it, settle and mine growth included (-Dme.noSettle to leave settle out).
 */
public class MineDumpTests {
    // where each search starts, authored on the base map and scaled to the world's map size
    private static final int MISTY_X = 48000, MISTY_Z = 36000, EREBOR_X = 67296 + 1900, EREBOR_Z = 22656 + 1500;
    private static final int MAX_RING = 40;
    private record Target(String structure, String set, int starts, int x, int z) {}

    private static final List<Target> TARGETS = List.of(
            new Target("misty_dwarf_mine", "misty_dwarf_mine", 64, MISTY_X, MISTY_Z),
            new Target("longbeards_hall", "longbeards", 16, EREBOR_X, EREBOR_Z),
            new Target("longbeards_hold", "longbeards_great_holds", 16, EREBOR_X, EREBOR_Z),
            new Target("longbeards_deep", "longbeards_great_holds", 16, EREBOR_X, EREBOR_Z));

    @GameTest(maxTicks = 20)
    public void mineDump(TestContext context) throws IOException {
        if (!Boolean.getBoolean("middleearth.mineDump")) {
            context.complete();
            return;
        }
        ServerWorld me = context.getWorld().getServer().getWorld(DimensionRegistryME.ME_WORLD_KEY);
        context.assertTrue(me != null, "the mine dump needs the Middle-earth world");
        Path out = Path.of("mine_dump").toAbsolutePath().resolve(System.getProperty("middleearth.dumpLabel", "dump"));
        Files.createDirectories(out);
        List<String> summary = new ArrayList<>();
        summary.add("seed " + me.getSeed() + " noSettle " + Boolean.getBoolean("me.noSettle"));
        for (Target target : TARGETS) {
            List<String> settle = new ArrayList<>();
            List<String> lines = dump(me, target, settle);
            Files.write(out.resolve(target.structure + ".txt"), lines);
            Files.write(out.resolve(target.structure + "_settle.txt"), settle);
            summary.add(target.structure + " " + lines.stream().filter(l -> l.startsWith("start ")).count() + " starts " + lines.size() + " lines; "
                    + settle.stream().filter(l -> l.startsWith("building ")).count() + " buildings, "
                    + settle.stream().filter(l -> l.startsWith("building ") && !l.endsWith(" move 0")).count() + " moved by settling");
        }
        Files.write(out.resolve("summary.txt"), summary);
        context.complete();
    }

    private static List<String> dump(ServerWorld world, Target target, List<String> settle) {
        var registries = world.getRegistryManager();
        Registry<Structure> structures = registries.getOrThrow(RegistryKeys.STRUCTURE);
        RegistryEntry<Structure> structure = structures.getEntry(MiddleEarth.id(target.structure)).orElseThrow(() -> new AssertionError("no structure " + target.structure));
        StructureSet set = registries.getOrThrow(RegistryKeys.STRUCTURE_SET).getOptional(RegistryKey.of(RegistryKeys.STRUCTURE_SET, MiddleEarth.id(target.set)))
                .orElseThrow(() -> new AssertionError("no structure set " + target.set)).value();
        if (!(set.placement() instanceof RandomSpreadStructurePlacement spread)) throw new AssertionError(target.set + " is not a random spread");
        StructureContext saving = StructureContext.from(world);
        long seed = world.getSeed();
        int originX = Math.floorDiv(SitedSpread.scaled(target.x) >> 4, spread.getSpacing());
        int originZ = Math.floorDiv(SitedSpread.scaled(target.z) >> 4, spread.getSpacing());
        List<String> lines = new ArrayList<>();
        int found = 0, regions = 0;
        for (int ring = 0; ring <= MAX_RING && found < target.starts; ring++)
            for (int dx = -ring; dx <= ring && found < target.starts; dx++)
                for (int dz = -ring; dz <= ring && found < target.starts; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                    regions++;
                    // getStartChunk takes any chunk of the region, not the region's index
                    ChunkPos chunk = spread.getStartChunk(seed, (originX + dx) * spread.getSpacing(), (originZ + dz) * spread.getSpacing());
                    // planned by the world's own structure-start stage, so the dump is exactly what worldgen keeps
                    StructureStart start = world.getChunk(chunk.x, chunk.z, ChunkStatus.STRUCTURE_STARTS, true).getStructureStart(structure.value());
                    if (start == null || !start.hasChildren()) continue;
                    found++;
                    lines.add("start " + chunk.x + " " + chunk.z + " pieces " + start.getChildren().size() + " box " + start.getBoundingBox());
                    settleMoves(world, structure, chunk, start, settle);
                    for (StructurePiece piece : start.getChildren()) lines.add(piece.toNbt(saving).toString());
                }
        lines.addFirst("regions " + regions + " from " + originX + " " + originZ + " spacing " + spread.getSpacing());
        return lines;
    }

    // the start planned again twice, as worldgen plans it and with settling off, so each building's move is measured
    private static void settleMoves(ServerWorld world, RegistryEntry<Structure> structure, ChunkPos chunk, StructureStart kept, List<String> out) {
        boolean was = StructureGround.settleBuildings;
        List<StructurePiece> planned = plan(world, structure, chunk), loose;
        StructureGround.settleBuildings = false;
        try {
            loose = plan(world, structure, chunk);
        } finally {
            StructureGround.settleBuildings = was;
        }
        out.add("start " + chunk.x + " " + chunk.z + " settling " + (was ? "on" : "off") + " fit " + (StructureFit.of(structure.getKey().orElseThrow().getValue()) != null)
                + " replan matches world " + same(planned, kept.getChildren()) + " pieces " + planned.size() + "/" + loose.size());
        if (planned.size() != loose.size()) return;
        int index = 0;
        for (StructureGround.Building building : StructureGround.buildings(planned)) {
            PoolStructurePiece first = building.pieces().getFirst();
            int settledY = first.getBoundingBox().getMinY(), looseY = loose.get(planned.indexOf(first)).getBoundingBox().getMinY();
            out.add("building " + index++ + " " + first.getPoolElement() + " pieces " + building.pieces().size() + " street " + building.onStreet()
                    + " bottom " + looseY + " -> " + settledY + " move " + (settledY - looseY));
        }
    }

    private static List<StructurePiece> plan(ServerWorld world, RegistryEntry<Structure> structure, ChunkPos chunk) {
        ChunkGenerator generator = world.getChunkManager().getChunkGenerator();
        return structure.value().createStructureStart(structure, world.getRegistryKey(), world.getRegistryManager(), generator, generator.getBiomeSource(),
                world.getChunkManager().getNoiseConfig(), world.getStructureTemplateManager(), world.getSeed(), chunk, 0, world,
                structure.value().getValidBiomes()::contains).getChildren();
    }

    private static boolean same(List<StructurePiece> a, List<StructurePiece> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (!a.get(i).getBoundingBox().equals(b.get(i).getBoundingBox())) return false;
        return true;
    }
}

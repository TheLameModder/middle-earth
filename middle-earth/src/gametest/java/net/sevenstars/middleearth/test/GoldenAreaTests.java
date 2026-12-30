package net.sevenstars.middleearth.test;

import com.mojang.datafixers.util.Pair;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.entry.RegistryEntryList;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.source.BiomeCoords;
import net.minecraft.world.biome.source.BiomeSource;
import net.minecraft.world.biome.source.util.MultiNoiseUtil;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.WorldChunk;
import net.minecraft.world.gen.structure.Structure;
import net.minecraft.registry.Registries;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.block.registration.BlockRegistryME;
import net.sevenstars.middleearth.block.registration.DecorativeBlockRegistryME;
import net.sevenstars.middleearth.block.registration.NatureBlockRegistryME;
import net.sevenstars.middleearth.block.registration.OreStoneSetRegistryME;
import net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME;
import net.sevenstars.middleearth.features.generation.biomes.caves.CaveType;
import net.sevenstars.middleearth.features.generation.biomes.surface.MapBasedCustomBiome;
import net.sevenstars.middleearth.features.generation.caves.MistyPeaks;
import net.sevenstars.middleearth.features.generation.chunkgen.map.MiddleEarthHeightMap;
import net.sevenstars.middleearth.features.generation.dimension.DimensionRegistryME;
import net.sevenstars.middleearth.features.generation.placement.SitedSpread;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPOutputStream;

/**
 * Generation must not change when only its bookkeeping does. Generates five 9x9 areas: one around a Longbeards hall in
 * the Iron Hills (the hold guard and structure shield), one in Moria's deeps under its three mountains (geodes, gems,
 * doubled mithril and the peaks' cave lakes), one under Gundabad (its densest orc mazes), and one each where an
 * Izheraban cave and a dripstone cave fill most of the area under the Misty Mountains (their pointed stones), and
 * hashes every chunk's block states and block entities. Each area must hold what it is there for (geode cores and gem
 * ores, mithril ore and deep water under Moria, orc sconces under Gundabad, each cave's pointed stone), and every area
 * but the hall must stand on Misty Mountains cave ground, so a match can't come from an area the changed code never
 * ran in and a map change can't move one off unnoticed. A missing hall fails rather than falling back. Each area's
 * centre is found from the world and stored with the hashes: if a map or climate change moves one, compare says so
 * instead of reporting changed chunks. A ring of chunks around each area is generated first
 * and left out of the hashes: whether a neighbour outside the area has decorated into an edge chunk yet depends on
 * load order, which may differ, so only the interior is compared. Run on a fresh world with a fixed seed
 * and generation on one thread (-Dmax.bg.threads=1 -Dmiddleearth.parallelGen=false). -Dmiddleearth.golden=record
 * writes golden_area.txt in the run folder; =compare checks against the stored hashes. Without the property it does
 * nothing, so suites skip it.
 */
public class GoldenAreaTests {
    private static final String MODE = System.getProperty("middleearth.golden", "");
    private static final int RADIUS = 4;
    // generated but not hashed. Decoration writes at most one chunk out (the feature step's blockStateWriteRadius), so
    // two rings decorate every chunk that can write into the area, and every chunk those read from, in a fixed order
    private static final int RING = 2;
    private static final int LOCATE_RADIUS = 40;
    // where the search for a Longbeards hall starts, in the Iron Hills, authored on the iteration-3 map
    private static final BlockPos NEAR_HALL = new BlockPos(SitedSpread.scaled(67296 + 1900), 100, SitedSpread.scaled(22656 + 1500));
    private static final BlockPos MORIA_DEEPS = new BlockPos(MistyPeaks.MORIA_X, 100, MistyPeaks.MORIA_Z);
    private static final BlockPos GUNDABAD = new BlockPos(MistyPeaks.GUNDABAD_X, 100, MistyPeaks.GUNDABAD_Z);
    // deep water: below this y it can only be a cave lake or a flooded passage
    private static final int DEEP_WATER_BELOW = 0;
    private static final String GOLDEN = "/golden/golden_area.txt";
    // the cave search: chunk columns around the cave's nearest column to Moria's deeps, each sampled every 16 blocks
    // between these heights
    private static final int SEARCH_RADIUS = 64;
    private static final int LOCATE_CAVE_BLOCKS = 12800, LOCATE_STEP_BLOCKS = 64;
    private static final int SEARCH_BOTTOM = -256, SEARCH_TOP = 640, SEARCH_STEP = 16;
    // a cave area's biome, and each Misty area's mountain ground, must reach more than half of its chunk columns
    private static final int CAVE_COVER = (2 * RADIUS + 1) * (2 * RADIUS + 1) / 2 + 1;
    // areas and their rings never overlap
    private static final int APART = 2 * (RADIUS + RING) + 1;

    @GameTest(maxTicks = 2_000_000)
    public void goldenArea(TestContext context) {
        if (MODE.isEmpty()) {
            context.complete();
            return;
        }
        ServerWorld me = context.getWorld().getServer().getWorld(DimensionRegistryME.ME_WORLD_KEY);
        context.assertTrue(me != null, "no Middle-earth world");
        Map<String, String> hashes = new LinkedHashMap<>();
        Map<BlockState, Integer> stateHashes = new IdentityHashMap<>();
        Map<String, ChunkPos> centres = centres(context, me);
        List<ChunkPos> centers = List.copyOf(centres.values());
        long[][] areaCounts = new long[centers.size()][COUNTED];
        List<String> names = List.copyOf(centres.keySet());
        for (int area = 0; area < centers.size(); area++) {
            ChunkPos center = centers.get(area);
            long start = System.nanoTime();
            for (int dx = -RADIUS - RING; dx <= RADIUS + RING; dx++)
                for (int dz = -RADIUS - RING; dz <= RADIUS + RING; dz++) me.getChunk(center.x + dx, center.z + dz);
            MiddleEarth.LOGGER.logInfoMsg("[golden] area " + names.get(area) + " generated in " + (System.nanoTime() - start) / 1_000_000 + " ms (measured)");
        }
        for (int area = 0; area < centers.size(); area++) {
            ChunkPos center = centers.get(area);
            for (int dx = -RADIUS; dx <= RADIUS; dx++)
                for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                    WorldChunk chunk = me.getChunk(center.x + dx, center.z + dz);
                    hashes.put((center.x + dx) + "," + (center.z + dz), Long.toHexString(hash(me, chunk, stateHashes, areaCounts[area])));
                }
        }
        long[] counts = new long[COUNTED];
        for (long[] area : areaCounts) for (int i = 0; i < COUNTED; i++) counts[i] += area[i];
        long izheraban = areaCounts[IZHERABAN_AREA][IZHERABAN], dripstone = areaCounts[DRIPSTONE_AREA][DRIPSTONE];
        long mithril = areaCounts[MORIA_AREA][MITHRIL], deepWater = areaCounts[MORIA_AREA][DEEP_WATER];
        long sconces = areaCounts[GUNDABAD_AREA][SCONCE];
        MiddleEarth.LOGGER.logInfoMsg("[golden] " + MODE + ": " + hashes.size() + " chunks, centres " + centres
                + ", geode cores " + counts[GEODE] + ", gem ores " + counts[GEM] + ", pointed Izheraban " + izheraban
                + ", pointed dripstone " + dripstone + ", mithril ore under Moria " + mithril + ", deep water under Moria "
                + deepWater + ", orc sconces under Gundabad " + sconces);
        context.assertTrue(counts[GEODE] > 0 && counts[GEM] > 0, "the areas hold no geode or no gem: geode cores "
                + counts[GEODE] + ", gem ores " + counts[GEM]);
        context.assertTrue(izheraban > 0, "the Izheraban cave area holds no pointed Izheraban");
        context.assertTrue(dripstone > 0, "the dripstone cave area holds no pointed dripstone");
        context.assertTrue(mithril > 0, "Moria's deeps hold no mithril ore");
        context.assertTrue(deepWater > 0, "Moria's deeps hold no water below y " + DEEP_WATER_BELOW);
        context.assertTrue(sconces > 0, "the deeps under Gundabad hold no orc tunnel sconce");
        try {
            if (MODE.equals("record")) record(centres, hashes);
            else {
                // a dump also compares, so a baseline run shows whether it reproduces the stored hashes
                if (MODE.equals("dump")) dump(me, centers);
                compare(context, centres, hashes);
            }
        } catch (IOException e) {
            throw new AssertionError("golden file", e);
        }
        context.complete();
    }

    // the nearest Longbeards hall to NEAR_HALL; a missing structure or no hall in reach fails the test
    private static BlockPos hall(TestContext context, ServerWorld me) {
        RegistryEntry<Structure> hall = me.getRegistryManager().getOrThrow(RegistryKeys.STRUCTURE)
                .getEntry(Identifier.of("middle-earth", "longbeards_hall")).orElse(null);
        context.assertTrue(hall != null, "the longbeards_hall structure is not registered");
        Pair<BlockPos, RegistryEntry<Structure>> found = me.getChunkManager().getChunkGenerator()
                .locateStructure(me, RegistryEntryList.of(hall), NEAR_HALL, LOCATE_RADIUS, false);
        context.assertTrue(found != null, "no Longbeards hall within " + LOCATE_RADIUS + " chunks of " + NEAR_HALL.toShortString());
        return found.getFirst();
    }

    private static final int GEODE = 0, GEM = 1, IZHERABAN = 2, DRIPSTONE = 3, MITHRIL = 4, DEEP_WATER = 5, SCONCE = 6, COUNTED = 7;
    private static final int MORIA_AREA = 1, GUNDABAD_AREA = 2, IZHERABAN_AREA = 3, DRIPSTONE_AREA = 4;

    private static Map<String, ChunkPos> centres(TestContext context, ServerWorld me) {
        Map<String, ChunkPos> centres = new LinkedHashMap<>();
        centres.put("hall", new ChunkPos(hall(context, me)));
        centres.put("moria_deeps", new ChunkPos(MORIA_DEEPS));
        centres.put("gundabad", new ChunkPos(GUNDABAD));
        for (RegistryKey<Biome> cave : List.of(BiomeKeyRegistryME.IZHERABAN_CAVE, BiomeKeyRegistryME.DRIPSTONE_CAVE)) {
            // the search starts at the cave's nearest column to Moria's deeps, found by a fixed spiral over the biome source
            Pair<BlockPos, RegistryEntry<Biome>> nearest = me.locateBiome(biome -> biome.matchesKey(cave), MORIA_DEEPS,
                    LOCATE_CAVE_BLOCKS, LOCATE_STEP_BLOCKS, SEARCH_STEP);
            context.assertTrue(nearest != null, "no " + cave.getValue() + " within " + LOCATE_CAVE_BLOCKS + " blocks of Moria's deeps");
            CaveColumns columns = new CaveColumns(me, new ChunkPos(nearest.getFirst()));
            ChunkPos centre = columns.nearestFilled(cave, centres.values());
            if (centre == null) context.assertTrue(false, "no area within " + SEARCH_RADIUS + " chunks is mostly " + cave.getValue()
                    + " (best cover " + columns.bestCover(cave) + " of " + CAVE_COVER + " needed; cave biomes seen by column: " + columns.seen + ")");
            centres.put(cave.getValue().getPath(), centre);
        }
        centres.forEach((name, centre) -> {
            if (!name.equals("hall")) {
                int misty = mistyColumns(centre);
                context.assertTrue(misty >= CAVE_COVER, "the " + name + " area at " + centre + " is off the Misty Mountains: "
                        + misty + " of its chunk columns on their cave ground, " + CAVE_COVER + " needed");
            }
        });
        return centres;
    }

    // chunk columns of an area whose map biome carries the Misty Mountains' caves, read at each chunk's middle
    private static int mistyColumns(ChunkPos centre) {
        int columns = 0;
        for (int dx = -RADIUS; dx <= RADIUS; dx++)
            for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                MapBasedCustomBiome biome = MiddleEarthHeightMap.getBiomeFromMap((centre.x + dx) * 16 + 8, (centre.z + dz) * 16 + 8);
                if (biome != null && biome.getBiome() != null && biome.getBiome().getCaveType() == CaveType.MISTIES) columns++;
            }
        return columns;
    }

    /**
     * Which cave biomes each chunk column around the origin reaches at any height. Reads only the biome source, so it
     * is the same every run and generates nothing.
     */
    private static final class CaveColumns {
        private final ChunkPos origin;
        private final int side = 2 * SEARCH_RADIUS + 1;
        private final List<RegistryKey<Biome>> kinds = List.of(BiomeKeyRegistryME.IZHERABAN_CAVE, BiomeKeyRegistryME.DRIPSTONE_CAVE);
        private final byte[] found = new byte[side * side];
        // how many columns reach each cave biome, for the failure message
        private final Map<String, Integer> seen = new java.util.TreeMap<>();

        CaveColumns(ServerWorld me, ChunkPos origin) {
            this.origin = origin;
            BiomeSource source = me.getChunkManager().getChunkGenerator().getBiomeSource();
            MultiNoiseUtil.MultiNoiseSampler sampler = me.getChunkManager().getNoiseConfig().getMultiNoiseSampler();
            for (int i = 0; i < found.length; i++) {
                int qx = BiomeCoords.fromChunk(origin.x - SEARCH_RADIUS + i / side) + 2;
                int qz = BiomeCoords.fromChunk(origin.z - SEARCH_RADIUS + i % side) + 2;
                java.util.Set<String> column = new java.util.HashSet<>();
                for (int y = SEARCH_BOTTOM; y <= SEARCH_TOP; y += SEARCH_STEP) {
                    RegistryEntry<Biome> biome = source.getBiome(qx, BiomeCoords.fromBlock(y), qz, sampler);
                    for (int k = 0; k < kinds.size(); k++) if (biome.matchesKey(kinds.get(k))) found[i] |= (byte) (1 << k);
                    biome.getKey().ifPresent(key -> column.add(key.getValue().getPath()));
                }
                for (String name : column) seen.merge(name, 1, Integer::sum);
            }
        }

        /**
         * The chunk nearest the origin whose area the cave reaches in more than half its columns, on Misty Mountains
         * ground in more than half, clear of the others.
         */
        ChunkPos nearestFilled(RegistryKey<Biome> cave, Iterable<ChunkPos> others) {
            int bit = 1 << kinds.indexOf(cave);
            ChunkPos best = null;
            long bestDistance = Long.MAX_VALUE;
            for (int cx = RADIUS; cx < side - RADIUS; cx++)
                for (int cz = RADIUS; cz < side - RADIUS; cz++) {
                    long distance = (long) (cx - SEARCH_RADIUS) * (cx - SEARCH_RADIUS) + (long) (cz - SEARCH_RADIUS) * (cz - SEARCH_RADIUS);
                    ChunkPos centre = new ChunkPos(origin.x - SEARCH_RADIUS + cx, origin.z - SEARCH_RADIUS + cz);
                    if (distance >= bestDistance || !clear(centre, others) || cover(bit, cx, cz) < CAVE_COVER) continue;
                    if (mistyColumns(centre) < CAVE_COVER) continue;
                    bestDistance = distance;
                    best = centre;
                }
            return best;
        }

        int bestCover(RegistryKey<Biome> cave) {
            int bit = 1 << kinds.indexOf(cave), best = 0;
            for (int cx = RADIUS; cx < side - RADIUS; cx++)
                for (int cz = RADIUS; cz < side - RADIUS; cz++) best = Math.max(best, cover(bit, cx, cz));
            return best;
        }

        private int cover(int bit, int cx, int cz) {
            int columns = 0;
            for (int dx = -RADIUS; dx <= RADIUS; dx++)
                for (int dz = -RADIUS; dz <= RADIUS; dz++) if ((found[(cx + dx) * side + cz + dz] & bit) != 0) columns++;
            return columns;
        }

        private static boolean clear(ChunkPos centre, Iterable<ChunkPos> others) {
            for (ChunkPos other : others)
                if (Math.max(Math.abs(centre.x - other.x), Math.abs(centre.z - other.z)) < APART) return false;
            return true;
        }
    }

    private static long hash(ServerWorld me, WorldChunk chunk, Map<BlockState, Integer> stateHashes, long[] counts) {
        long h = 1125899906842597L;
        ChunkSection[] sections = chunk.getSectionArray();
        for (int i = 0; i < sections.length; i++) {
            ChunkSection section = sections[i];
            int bottom = chunk.sectionIndexToCoord(i) * 16;
            for (int y = 0; y < 16; y++)
                for (int z = 0; z < 16; z++)
                    for (int x = 0; x < 16; x++) {
                        BlockState state = section.getBlockState(x, y, z);
                        h = 31 * h + stateHashes.computeIfAbsent(state, s -> s.toString().hashCode());
                        count(state, bottom + y, counts);
                    }
        }
        List<BlockEntity> entities = new ArrayList<>(chunk.getBlockEntities().values());
        entities.sort(Comparator.comparingLong(e -> e.getPos().asLong()));
        for (BlockEntity e : entities)
            h = 31 * h + (e.getPos().asLong() + "" + e.createNbtWithIdentifyingData(me.getRegistryManager())).hashCode();
        return h;
    }

    private static void count(BlockState state, int y, long[] counts) {
        if (state.isOf(NatureBlockRegistryME.GEM_ORE)) counts[GEM]++;
        else if (state.isOf(BlockRegistryME.POINTED_IZHERABAN)) counts[IZHERABAN]++;
        else if (state.isOf(Blocks.POINTED_DRIPSTONE)) counts[DRIPSTONE]++;
        else if (state.isOf(OreStoneSetRegistryME.MEDGON.mithril_ore())) counts[MITHRIL]++;
        else if (state.isOf(Blocks.WATER) && y < DEEP_WATER_BELOW) counts[DEEP_WATER]++;
        else if (state.isOf(DecorativeBlockRegistryME.ORCISH_WALL_SCONCE)) counts[SCONCE]++;
        else if (Registries.BLOCK.getId(state.getBlock()).getPath().startsWith("budding_")) counts[GEODE]++;
    }

    private static final String CENTRE = "centre";

    // every block state and block entity of the hashed chunks, one text line each, so two runs can be diffed by position
    private static void dump(ServerWorld me, List<ChunkPos> centers) throws IOException {
        Path out = Path.of("golden_dump.txt.gz").toAbsolutePath();
        try (Writer w = new OutputStreamWriter(new GZIPOutputStream(Files.newOutputStream(out)), StandardCharsets.UTF_8)) {
            for (ChunkPos center : centers)
                for (int dx = -RADIUS; dx <= RADIUS; dx++)
                    for (int dz = -RADIUS; dz <= RADIUS; dz++) dumpChunk(me, me.getChunk(center.x + dx, center.z + dz), w);
        }
        MiddleEarth.LOGGER.logInfoMsg("[golden] dump written to " + out);
    }

    private static void dumpChunk(ServerWorld me, WorldChunk chunk, Writer w) throws IOException {
        ChunkPos pos = chunk.getPos();
        ChunkSection[] sections = chunk.getSectionArray();
        // one line per section: its states in y, z, x order, run-length coded
        for (int i = 0; i < sections.length; i++) {
            StringBuilder line = new StringBuilder().append(pos.x).append(' ').append(pos.z).append(' ').append(chunk.sectionIndexToCoord(i));
            BlockState run = null;
            int length = 0;
            for (int y = 0; y < 16; y++)
                for (int z = 0; z < 16; z++)
                    for (int x = 0; x < 16; x++) {
                        BlockState state = sections[i].getBlockState(x, y, z);
                        if (state == run) {
                            length++;
                            continue;
                        }
                        if (run != null) line.append(' ').append(length).append('*').append(run);
                        run = state;
                        length = 1;
                    }
            line.append(' ').append(length).append('*').append(run).append('\n');
            w.write(line.toString());
        }
        List<BlockEntity> entities = new ArrayList<>(chunk.getBlockEntities().values());
        entities.sort(Comparator.comparingLong(e -> e.getPos().asLong()));
        for (BlockEntity e : entities)
            w.write("be " + e.getPos().toShortString() + " " + e.createNbtWithIdentifyingData(me.getRegistryManager()) + "\n");
    }

    private static void record(Map<String, ChunkPos> centres, Map<String, String> hashes) throws IOException {
        List<String> lines = new ArrayList<>();
        centres.forEach((name, centre) -> lines.add(CENTRE + " " + name + " " + centre.x + "," + centre.z));
        hashes.forEach((k, v) -> lines.add(k + " " + v));
        Files.write(Path.of("golden_area.txt").toAbsolutePath(), lines, StandardCharsets.UTF_8);
    }

    private static void compare(TestContext context, Map<String, ChunkPos> centres, Map<String, String> hashes) throws IOException {
        Map<String, String> golden = new LinkedHashMap<>();
        Map<String, String> goldenCentres = new LinkedHashMap<>();
        try (InputStream in = GoldenAreaTests.class.getResourceAsStream(GOLDEN)) {
            context.assertTrue(in != null, "no stored golden hashes");
            for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                String[] parts = line.trim().split(" ");
                if (parts.length == 2) golden.put(parts[0], parts[1]);
                else if (parts.length == 3 && parts[0].equals(CENTRE)) goldenCentres.put(parts[1], parts[2]);
            }
        }
        Map<String, String> now = new LinkedHashMap<>();
        centres.forEach((name, centre) -> now.put(name, centre.x + "," + centre.z));
        context.assertTrue(goldenCentres.equals(now), "the area moved: re-record (golden centres " + goldenCentres
                + ", now " + now + ")");
        context.assertTrue(golden.keySet().equals(hashes.keySet()), "a different area: golden " + golden.keySet() + ", now " + hashes.keySet());
        StringBuilder differ = new StringBuilder();
        hashes.forEach((k, v) -> {
            if (!v.equals(golden.get(k))) differ.append(' ').append(k);
        });
        context.assertTrue(differ.isEmpty(), "chunks generated differently:" + differ);
    }
}

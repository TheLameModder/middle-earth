package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.BlockState;
import net.minecraft.fluid.FluidState;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.biome.source.BiomeCoords;
import net.minecraft.world.chunk.WorldChunk;
import net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME;
import net.sevenstars.middleearth.features.generation.chunkgen.map.LoreStreams;
import net.sevenstars.middleearth.features.generation.dimension.DimensionRegistryME;
import net.sevenstars.middleearth.features.generation.map.MiddleEarthMapConfigs;
import net.sevenstars.middleearth.features.water.ice.RiverIce;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Gated survey of Mirrormere's whole rim on generated chunks. It generates every chunk round the lake, a few a tick, and
 * reads each one as it comes: each column's floor (the top block water can't pass through), its highest water and the
 * block its lake water lies on. Lake water is still water (or ice) at the lake's level over a lower floor. A rim gap is
 * lake water beside a column whose floor doesn't reach the lake's level and whose water, if any, lies more than a block
 * under it, so the lake would spill there, except in a hand-drawn stream's own channel. Down the outlet, water beside
 * lower water is the river's own step, counted apart and held to MAX_STEP; dry ground under the water beside it is a gap
 * everywhere. It also counts what lies on the
 * lake's surface, what its bed is made of and the one-column islets standing in it. Writes mirrormere_rim.csv,
 * mirrormere_floor.csv and mirrormere_surface.txt to the run folder, then fails on any rim gap, on fewer lake columns
 * than before the shore was graded (in all, and down the outlet), on anything lying on the water but bank ice, the leaves
 * of shore trees and reeds at the very edge, or on any lake column left with the plain pond biome. Off unless -Dmiddleearth.waterSurvey=true.
 */
public class MirrormereRimTests {
    private static final Logger LOG = LoggerFactory.getLogger("middle-earth-water-survey");
    private static final int LEVEL = 190;
    // the lake and 48 blocks round it, and its outflow south to z 73440, chunk-aligned
    private static final int MIN_X = 97488, MAX_X = 97839, MIN_Z = 72784, MAX_Z = 73439;
    private static final int CHUNKS_PER_TICK = 4, MAX_TICKS = 600;
    // lake columns measured with the inflow and shore-gap fixes in, before the shore was graded: in all, and south of the
    // lake's own box (z over LAKE_MAX_Z), down the outlet
    private static final int LAKE_COLUMNS_BEFORE = 53029, OUTLET_COLUMNS_BEFORE = 5853, LAKE_MAX_Z = 73175;
    // how far out from a gap the lowest floor is looked for, to give the drop's full depth
    private static final int DROP_REACH = 16;
    // the deepest step the outlet's river may take beside the lake's water
    private static final int MAX_STEP = 3;
    private static final int[] DX = {1, -1, 0, 0}, DZ = {0, 0, 1, -1};

    private static final int W = MAX_X - MIN_X + 1, D = MAX_Z - MIN_Z + 1;
    private static final int CHUNKS_X = W / 16, CHUNKS = CHUNKS_X * (D / 16);

    private static boolean enabled() {
        return Boolean.getBoolean("middleearth.waterSurvey");
    }

    // per column: the floor, the highest water (Integer.MIN_VALUE for none), whether lake water stands at the level, the
    // column's top block, the ice or else the block directly over the water, what the lake water lies on, and whether its biome at the level is still the plain pond
    private record Columns(int[] floor, int[] water, boolean[] lake, String[] onTop, String[] onLake, String[] bed, boolean[] pond) {
        int at(int x, int z) {
            return (x - MIN_X) * D + (z - MIN_Z);
        }

        boolean inside(int x, int z) {
            return x >= MIN_X && x <= MAX_X && z >= MIN_Z && z <= MAX_Z;
        }
    }

    @GameTest(maxTicks = MAX_TICKS)
    public void mirrormereRim(TestContext ctx) {
        if (!enabled()) {
            ctx.complete();
            return;
        }
        ServerWorld me = ctx.getWorld().getServer().getWorld(DimensionRegistryME.ME_WORLD_KEY);
        // with the survey asked for, a run without Middle-earth must not pass as a clean rim
        ctx.assertTrue(me != null, "the Mirrormere rim survey needs the Middle-earth world in this run");
        ctx.assertTrue(CHUNKS / CHUNKS_PER_TICK < MAX_TICKS - 50, "the area is too large to generate in " + MAX_TICKS + " ticks");
        Columns cols = new Columns(new int[W * D], new int[W * D], new boolean[W * D], new String[W * D], new String[W * D], new String[W * D], new boolean[W * D]);
        generate(ctx, me, cols, 0);
    }

    // a few chunks a tick, so no single tick runs long enough for the server's watchdog. Each chunk is read as soon as it
    // is generated: loaded chunks unload within a few ticks, and reading them all at the end would load them back at once
    private static void generate(TestContext ctx, ServerWorld me, Columns cols, int next) {
        int end = Math.min(CHUNKS, next + CHUNKS_PER_TICK);
        BlockPos.Mutable pos = new BlockPos.Mutable();
        for (int c = next; c < end; c++) readChunk(me.getChunk((MIN_X >> 4) + c % CHUNKS_X, (MIN_Z >> 4) + c / CHUNKS_X), cols, pos);
        if (end < CHUNKS) {
            ctx.waitAndRun(1, () -> generate(ctx, me, cols, end));
            return;
        }
        survey(ctx, cols, "seed " + me.getSeed() + ", relief " + Path.of(MiddleEarthMapConfigs.MOD_DATA, "relief").toAbsolutePath());
    }

    private static void readChunk(WorldChunk chunk, Columns cols, BlockPos.Mutable pos) {
        int x0 = chunk.getPos().getStartX(), z0 = chunk.getPos().getStartZ();
        for (int x = x0; x < x0 + 16; x++)
            for (int z = z0; z < z0 + 16; z++) {
                int i = cols.at(x, z);
                int y = chunk.sampleHeightmap(Heightmap.Type.WORLD_SURFACE, x, z);
                BlockState top = chunk.getBlockState(pos.set(x, y, z));
                // the heightmap's top may be the first air above the column
                if (top.isAir() && y > chunk.getBottomY()) top = chunk.getBlockState(pos.set(x, --y, z));
                cols.onTop()[i] = top.isAir() || !top.getFluidState().isEmpty() ? "" : Registries.BLOCK.getId(top.getBlock()).toString();
                BlockState state = top;
                int water = Integer.MIN_VALUE;
                while (y > chunk.getBottomY() && !isFloor(chunk, pos, state)) {
                    if (water == Integer.MIN_VALUE && (state.getFluidState().isIn(FluidTags.WATER) || state.isIn(BlockTags.ICE))) water = y;
                    state = chunk.getBlockState(pos.set(x, --y, z));
                }
                cols.floor()[i] = y;
                cols.water()[i] = water;
                FluidState atLevel = chunk.getFluidState(pos.set(x, LEVEL, z));
                boolean still = atLevel.isIn(FluidTags.WATER) && atLevel.isStill() || chunk.getBlockState(pos).isIn(BlockTags.ICE);
                // flowing water at the level is lake water already spilling, so it counts as the rim's outside
                cols.lake()[i] = y < LEVEL && still;
                BlockState over = chunk.getBlockState(pos.set(x, LEVEL, z));
                if (!over.isIn(BlockTags.ICE)) over = chunk.getBlockState(pos.set(x, LEVEL + 1, z));
                cols.onLake()[i] = !cols.lake()[i] || over.isAir() ? "" : Registries.BLOCK.getId(over.getBlock()).toString();
                cols.bed()[i] = cols.lake()[i] ? Registries.BLOCK.getId(state.getBlock()).toString() : "";
                cols.pond()[i] = chunk.getBiomeForNoiseGen(BiomeCoords.fromBlock(x), BiomeCoords.fromBlock(LEVEL), BiomeCoords.fromBlock(z))
                        .matchesKey(BiomeKeyRegistryME.POND);
            }
    }

    // ground that holds water up: any block with a collision shape (mire's is short of a full block), not air, fluid, ice,
    // leaves overhanging the shore or a plant
    private static boolean isFloor(WorldChunk chunk, BlockPos pos, BlockState state) {
        if (state.isAir() || !state.getFluidState().isEmpty() || state.isIn(BlockTags.ICE) || state.isIn(BlockTags.LEAVES)) return false;
        return !state.getCollisionShape(chunk, pos).isEmpty();
    }

    private static void survey(TestContext ctx, Columns cols, String source) {
        List<String> gaps = new ArrayList<>();
        gaps.add("lake_x,lake_z,side_x,side_z,side_floor,side_water,blocks_short,lowest_within_" + DROP_REACH + ",drop");
        Map<String, Integer> surface = new TreeMap<>(), bed = new TreeMap<>();
        List<String> islets = new ArrayList<>();
        int lakeColumns = 0, outletColumns = 0, rimColumns = 0, gapColumns = 0, deepest = 0, onWater = 0, pondColumns = 0;
        int outletSteps = 0, deepestStep = 0;
        for (int x = MIN_X; x <= MAX_X; x++)
            for (int z = MIN_Z; z <= MAX_Z; z++) {
                int i = cols.at(x, z);
                if (!cols.lake()[i]) {
                    if (islet(cols, x, z)) islets.add(x + " " + z + " " + cols.floor()[i] + " " + cols.onTop()[i]);
                    continue;
                }
                lakeColumns++;
                if (z > LAKE_MAX_Z) outletColumns++;
                String on = cols.onLake()[i];
                if (!on.isEmpty()) {
                    surface.merge(on, 1, Integer::sum);
                    boolean allowed = on.endsWith("ice") ? nearBank(cols, x, z, RiverIce.EDGE_ICE)
                            : on.endsWith("_leaves") || on.equals("middle-earth:reeds") && nearBank(cols, x, z, 1);
                    if (!allowed) onWater++;
                }
                if (cols.pond()[i]) pondColumns++;
                bed.merge(cols.bed()[i], 1, Integer::sum);
                boolean rim = false, gap = false;
                for (int d = 0; d < 4; d++) {
                    int sx = x + DX[d], sz = z + DZ[d];
                    if (!cols.inside(sx, sz) || cols.lake()[cols.at(sx, sz)]) continue;
                    rim = true;
                    int side = cols.floor()[cols.at(sx, sz)], water = cols.water()[cols.at(sx, sz)];
                    // ground up to the lake's level holds it; beside it, only water may stand a block lower
                    if (side >= LEVEL || water >= LEVEL - 1 || LoreStreams.waterTop(sx, sz) != Integer.MIN_VALUE) continue;
                    // down the outlet, the river stepping down beside the lake's water is no gap
                    if (z > LAKE_MAX_Z && water != Integer.MIN_VALUE) {
                        outletSteps++;
                        deepestStep = Math.max(deepestStep, LEVEL - water);
                        continue;
                    }
                    gap = true;
                    int lowest = lowestOut(cols, sx, sz, DX[d], DZ[d]);
                    deepest = Math.max(deepest, LEVEL - lowest);
                    gaps.add(x + "," + z + "," + sx + "," + sz + "," + side + "," + (water == Integer.MIN_VALUE ? "" : water) + ","
                            + (LEVEL - Math.max(side + 1, water)) + "," + lowest + "," + (LEVEL - lowest));
                }
                if (rim) rimColumns++;
                if (gap) gapColumns++;
            }
        write(ctx, "mirrormere_rim.csv", gaps);
        write(ctx, "mirrormere_floor.csv", floorGrid(cols));
        List<String> lines = new ArrayList<>();
        lines.add(source);
        lines.add("lake columns " + lakeColumns + " (" + outletColumns + " down the outlet), rim columns " + rimColumns + ", rim columns with a gap " + gapColumns + ", deepest drop " + deepest);
        lines.add("outlet steps (water beside lower water down the outlet) " + outletSteps + ", deepest " + deepestStep);
        lines.add("lake bed (block: columns):");
        bed.forEach((id, n) -> lines.add("  " + id + ": " + n));
        lines.add("lake columns with something on them that doesn't belong " + onWater + ", lake columns left as plain pond " + pondColumns);
        lines.add("on the lake surface (block: columns):");
        surface.forEach((id, n) -> lines.add("  " + id + ": " + n));
        lines.add("one-column islets (x z floor top): " + islets.size());
        lines.addAll(islets);
        write(ctx, "mirrormere_surface.txt", lines);
        LOG.info("Mirrormere rim (measured; {}): {} lake columns, {} on the rim, {} rim columns with a gap, deepest drop {}; {} outlet steps, deepest {}; surface {}; bed {}; {} islets; {} plain pond",
                source, lakeColumns, rimColumns, gapColumns, deepest, outletSteps, deepestStep, surface, bed, islets.size(), pondColumns);
        ctx.assertTrue(lakeColumns > 0, "no lake water found at y " + LEVEL);
        ctx.assertTrue(lakeColumns >= LAKE_COLUMNS_BEFORE, lakeColumns + " lake columns, fewer than the " + LAKE_COLUMNS_BEFORE + " before the shore was graded");
        ctx.assertTrue(outletColumns >= OUTLET_COLUMNS_BEFORE, outletColumns + " lake columns down the outlet, fewer than the " + OUTLET_COLUMNS_BEFORE + " before");
        ctx.assertTrue(deepestStep <= MAX_STEP, "the outlet steps down " + deepestStep + " beside the lake's water, over " + MAX_STEP);
        ctx.assertTrue(gapColumns == 0, gapColumns + " rim columns let the lake spill, deepest drop " + deepest + "; see mirrormere_rim.csv");
        ctx.assertTrue(onWater == 0, onWater + " lake columns hold something that doesn't belong on the water: " + surface);
        ctx.assertTrue(pondColumns == 0, pondColumns + " lake columns kept the plain pond biome");
        ctx.complete();
    }

    // the lowest floor straight out from a gap, through the dry ground beyond the rim
    private static int lowestOut(Columns cols, int x, int z, int dx, int dz) {
        int lowest = cols.floor()[cols.at(x, z)];
        for (int r = 1; r <= DROP_REACH; r++) {
            int px = x + dx * r, pz = z + dz * r;
            if (!cols.inside(px, pz) || cols.lake()[cols.at(px, pz)]) break;
            lowest = Math.min(lowest, cols.floor()[cols.at(px, pz)]);
        }
        return lowest;
    }

    // within reach blocks of a column that isn't lake, straight out along an axis
    private static boolean nearBank(Columns cols, int x, int z, int reach) {
        for (int d = 0; d < 4; d++)
            for (int r = 1; r <= reach; r++) {
                int sx = x + DX[d] * r, sz = z + DZ[d] * r;
                if (cols.inside(sx, sz) && !cols.lake()[cols.at(sx, sz)]) return true;
            }
        return false;
    }

    // a single dry column with lake water on all four sides
    private static boolean islet(Columns cols, int x, int z) {
        for (int d = 0; d < 4; d++) {
            int sx = x + DX[d], sz = z + DZ[d];
            if (!cols.inside(sx, sz) || !cols.lake()[cols.at(sx, sz)]) return false;
        }
        return true;
    }

    // every column's floor less the lake's level, a row per z, west to east
    private static List<String> floorGrid(Columns cols) {
        List<String> rows = new ArrayList<>();
        rows.add("z\\x from " + MIN_X + " to " + MAX_X + "; floor minus " + LEVEL + ", W where lake water stands");
        StringBuilder row = new StringBuilder();
        for (int z = MIN_Z; z <= MAX_Z; z++) {
            row.setLength(0);
            row.append(z);
            for (int x = MIN_X; x <= MAX_X; x++) {
                int i = cols.at(x, z);
                row.append(',').append(cols.lake()[i] ? "W" : Integer.toString(cols.floor()[i] - LEVEL));
            }
            rows.add(row.toString());
        }
        return rows;
    }

    private static void write(TestContext ctx, String name, List<String> rows) {
        try {
            Files.write(Path.of(name), rows);
        } catch (IOException e) {
            LOG.error("Could not write {}", name, e);
            ctx.assertTrue(false, "could not write " + name);
        }
    }
}

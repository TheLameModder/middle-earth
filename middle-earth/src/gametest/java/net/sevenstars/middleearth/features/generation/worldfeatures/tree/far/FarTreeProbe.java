package net.sevenstars.middleearth.features.generation.worldfeatures.tree.far;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Test access to the far tree table and push, for FarTreeMeasureTests: generates plots, reads back what was recorded,
 * and times the parts. Numbers it calls "modelled" are worked out from the measured ones, not run.
 */
public final class FarTreeProbe {
    private static final int PLAYERS = 100;
    // chunks a second a player brings into the ring: sprinting (5.6 blocks a second) and riding, ring 97 chunks across
    private static final double SPRINT = 34, RIDE = 120;
    private static final int RING_VIEW = 12;
    private static final List<Integer> SIZES = new ArrayList<>();
    // the crown, from its bottom to the tree's top, in this many equal bands
    public static final int BANDS = 8;
    private static final int SCAN_MARGIN = 2;

    private FarTreeProbe() {
    }

    public static boolean enabled() {
        return FarTrees.ENABLED;
    }

    public static String measureSite(ServerWorld world, String name, int x0, int z0, int side) {
        long trees0 = FarTreeRecorder.TREES.sum(), nanos0 = FarTreeRecorder.NANOS.sum();
        long genStart = System.nanoTime();
        // one chunk round the plot too, so every plot chunk has its neighbours' trees placed
        for (int cx = x0 - 1; cx <= x0 + side; cx++)
            for (int cz = z0 - 1; cz <= z0 + side; cz++) world.getChunk(cx, cz);
        long genNanos = System.nanoTime() - genStart;
        long trees = FarTreeRecorder.TREES.sum() - trees0, nanos = FarTreeRecorder.NANOS.sum() - nanos0;
        FarTreeTable table = FarTreeTable.of(world);
        load(table, x0, z0, side);
        List<Integer> sizes = new ArrayList<>();
        int held = 0, bare = 0;
        for (int cx = x0; cx < x0 + side; cx++)
            for (int cz = z0; cz < z0 + side; cz++) {
                FarTreeSummary[] t = table.chunk(cx, cz);
                if (t == null) t = new FarTreeSummary[0];
                held += t.length;
                if (t.length == 0) bare++;
                sizes.add(FarTreeTable.encodedSize(t));
            }
        SIZES.addAll(sizes);
        int[] s = sizes.stream().mapToInt(Integer::intValue).sorted().toArray();
        return String.format(Locale.ROOT, "SITE %s chunks %d | recorded this run %d trees (%d chunks generated incl. border, %.0f ms) | record %.1f us a tree | "
                        + "held in plot %d trees, %.2f a chunk, %d chunks bare | bytes a chunk mean %.1f median %d p90 %d max %d (measured)",
                name, s.length, trees, (side + 2) * (side + 2), genNanos / 1e6, trees == 0 ? 0 : nanos / 1e3 / trees, held, held / (double) s.length, bare,
                Arrays.stream(s).average().orElse(0), s[s.length / 2], s[(int) (s.length * 0.9)], s[s.length - 1]);
    }

    public static String roundTrip(ServerWorld world, int x0, int z0, int side) {
        FarTreeTable table = FarTreeTable.of(world);
        load(table, x0, z0, side);
        List<FarTreeSummary[]> before = new ArrayList<>();
        for (int cx = x0; cx < x0 + side; cx++)
            for (int cz = z0; cz < z0 + side; cz++) before.add(table.chunk(cx, cz));
        table.flushAndForget();
        load(table, x0, z0, side);
        int i = 0, differ = 0;
        for (int cx = x0; cx < x0 + side; cx++)
            for (int cz = z0; cz < z0 + side; cz++) {
                FarTreeSummary[] a = before.get(i++), b = table.chunk(cx, cz);
                if (a == null || b == null || !sameTrees(a, b)) differ++;
            }
        return differ == 0 ? "ROUND-TRIP OK " + before.size() + " chunks read back from disk unchanged"
                : "ROUND-TRIP FAILED " + differ + " of " + before.size() + " chunks differ after a write and read";
    }

    // the table keeps a chunk's trees in recording order, which the file keeps too
    private static boolean sameTrees(FarTreeSummary[] a, FarTreeSummary[] b) {
        return Arrays.equals(a, b);
    }

    public static String budget(ServerWorld world, int chunkX, int chunkZ) {
        double mean = SIZES.stream().mapToInt(Integer::intValue).average().orElse(0);
        int ring = FarTreePush.ringChunks(RING_VIEW);
        FarTreeTable table = FarTreeTable.of(world);
        int far = FarTreePush.FAR_CHUNKS;
        load(table, chunkX - far, chunkZ - far, 2 * far + 1);
        FarTreePush.Seen seen = new FarTreePush.Seen();
        long start = System.nanoTime();
        int batches = 0;
        long bytes0 = FarTreePush.BYTES.sum();
        while (seen.cursor >= 0 && batches < 10_000) {
            int before = seen.sent.size();
            FarTreePush.batch(table, seen, chunkX, chunkZ, RING_VIEW);
            batches++;
            if (seen.sent.size() == before) break;
        }
        long nanos = System.nanoTime() - start;
        int walked = seen.sent.size();
        double nsChunk = walked == 0 ? 0 : nanos / (double) walked;
        return String.format(Locale.ROOT, "BUDGET far %d view %d: ring %d chunks | measured: batches walked %d chunks in %d batches, %.0f ns a chunk, %d bytes sent from generated chunks | "
                        + "modelled at %.1f bytes a chunk: fill %.0f KB a player; sprint %.1f KB/s, ride %.1f KB/s a player; %d players %.0f-%.0f KB/s; "
                        + "push worker %.2f-%.2f ms a second for %d players",
                far, RING_VIEW, ring, walked, batches, nsChunk, FarTreePush.BYTES.sum() - bytes0,
                mean, ring * mean / 1024, SPRINT * mean / 1024, RIDE * mean / 1024, PLAYERS, PLAYERS * SPRINT * mean / 1024, PLAYERS * RIDE * mean / 1024,
                PLAYERS * SPRINT * nsChunk / 1e6, PLAYERS * RIDE * nsChunk / 1e6, PLAYERS);
    }

    /**
     * Each species' crown profile, measured from the trees really standing in the plots: per band, the widest leaf as a
     * share of the tree's crown radius, averaged; where the trunk ends as a share of the height; its commonest leaf
     * block. Writes one JSON per species into dir and returns a line with how far single trees stray from their
     * species' profile.
     */
    public static String profiles(ServerWorld world, int[][] plots, int side, Path dir) throws IOException {
        Map<Integer, Species> all = new HashMap<>();
        FarTreeTable table = FarTreeTable.of(world);
        List<double[]> perTree = new ArrayList<>();
        List<Integer> treeSpecies = new ArrayList<>();
        for (int[] plot : plots)
            for (int cx = plot[0]; cx < plot[0] + side; cx++)
                for (int cz = plot[1]; cz < plot[1] + side; cz++) {
                    FarTreeSummary[] trees = table.chunk(cx, cz);
                    if (trees == null) continue;
                    for (FarTreeSummary t : trees) {
                        Species sp = all.computeIfAbsent(t.species(), k -> new Species());
                        double[] bands = scan(world, cx, cz, t, sp);
                        if (bands == null) continue;
                        perTree.add(bands);
                        treeSpecies.add(t.species());
                        sp.trees++;
                        for (int b = 0; b < BANDS; b++) sp.bands[b] += bands[b];
                    }
                }
        Files.createDirectories(dir);
        double err = 0;
        for (int i = 0; i < perTree.size(); i++) {
            Species sp = all.get(treeSpecies.get(i));
            for (int b = 0; b < BANDS; b++) err += Math.abs(perTree.get(i)[b] - sp.bands[b] / sp.trees);
        }
        for (Map.Entry<Integer, Species> e : all.entrySet()) {
            Species sp = e.getValue();
            if (sp.trees == 0) continue;
            String log = Registries.BLOCK.getId(Registries.BLOCK.get(e.getKey())).toString();
            StringBuilder profile = new StringBuilder();
            for (int b = 0; b < BANDS; b++) profile.append(b == 0 ? "" : ", ").append(String.format(Locale.ROOT, "%.2f", sp.bands[b] / sp.trees));
            String json = String.format(Locale.ROOT, "{\n  \"log\": \"%s\",\n  \"leaves\": \"%s\",\n  \"profile\": [%s],\n  \"trunk_top\": %.2f,\n  \"measured_trees\": %d\n}\n",
                    log, sp.commonestLeaf(), profile, sp.trunkTop / sp.trees, sp.trees);
            Files.writeString(dir.resolve(log.substring(log.indexOf(':') + 1) + ".json"), json);
        }
        return String.format(Locale.ROOT, "PROFILES %d species from %d trees (measured) | a tree's bands stray from its species' profile by %.2f of its crown radius on average",
                all.size(), perTree.size(), perTree.isEmpty() ? 0 : err / (perTree.size() * BANDS));
    }

    // one standing tree's widest leaf per band, as a share of its crown radius; null if no leaves are found
    private static double[] scan(ServerWorld world, int cx, int cz, FarTreeSummary t, Species sp) {
        int bx = (cx << 4) + t.localX(), bz = (cz << 4) + t.localZ();
        int mx = bx + t.leanX(), mz = bz + t.leanZ(), reach = t.crownRadius() + SCAN_MARGIN;
        int y0 = t.baseY() + t.crownBottom(), y1 = t.baseY() + t.height() - 1, span = Math.max(1, y1 - y0 + 1);
        double[] bands = new double[BANDS];
        boolean any = false;
        BlockPos.Mutable at = new BlockPos.Mutable();
        for (int y = y0; y <= y1; y++) {
            int band = Math.min(BANDS - 1, (y - y0) * BANDS / span);
            for (int dx = -reach; dx <= reach; dx++)
                for (int dz = -reach; dz <= reach; dz++) {
                    BlockState state = world.getBlockState(at.set(mx + dx, y, mz + dz));
                    if (!state.isIn(BlockTags.LEAVES)) continue;
                    any = true;
                    sp.leaves.merge(state.getBlock(), 1, Integer::sum);
                    bands[band] = Math.max(bands[band], Math.sqrt(dx * dx + dz * dz) / Math.max(1, t.crownRadius()));
                }
        }
        int top = t.baseY();
        while (top < y1 && world.getBlockState(at.set(bx, top + 1, bz)).isIn(BlockTags.LOGS)) top++;
        sp.trunkTop += (top - t.baseY() + 1) / (double) Math.max(1, t.height());
        return any ? bands : null;
    }

    private static final class Species {
        final double[] bands = new double[BANDS];
        final Map<Block, Integer> leaves = new HashMap<>();
        double trunkTop;
        int trees;

        String commonestLeaf() {
            return leaves.entrySet().stream().max(Map.Entry.comparingByValue()).map(e -> Registries.BLOCK.getId(e.getKey()).toString()).orElse("");
        }
    }

    /**
     * Recorded trees against trunks really standing: a recorded base that isn't a log now, and a standing trunk foot
     * (a log over ground that isn't log or leaves) with no record, both counted over the plots after generation.
     */
    public static String standing(ServerWorld world, int[][] plots, int side) {
        FarTreeTable table = FarTreeTable.of(world);
        int recorded = 0, gone = 0, feet = 0, unrecorded = 0;
        BlockPos.Mutable at = new BlockPos.Mutable();
        for (int[] plot : plots)
            for (int cx = plot[0]; cx < plot[0] + side; cx++)
                for (int cz = plot[1]; cz < plot[1] + side; cz++) {
                    FarTreeSummary[] trees = table.chunk(cx, cz);
                    if (trees == null) trees = new FarTreeSummary[0];
                    java.util.Set<Long> bases = new java.util.HashSet<>();
                    for (FarTreeSummary t : trees) {
                        recorded++;
                        int x = (cx << 4) + t.localX(), z = (cz << 4) + t.localZ();
                        bases.add(BlockPos.asLong(x, t.baseY(), z));
                        if (!world.getBlockState(at.set(x, t.baseY(), z)).isIn(BlockTags.LOGS)) gone++;
                    }
                    for (int lx = 0; lx < 16; lx++)
                        for (int lz = 0; lz < 16; lz++) {
                            int x = (cx << 4) + lx, z = (cz << 4) + lz;
                            int top = world.getTopY(Heightmap.Type.WORLD_SURFACE, x, z);
                            for (int y = top; y > top - FOOT_SCAN; y--) {
                                if (!world.getBlockState(at.set(x, y, z)).isIn(BlockTags.LOGS)) continue;
                                BlockState below = world.getBlockState(at.set(x, y - 1, z));
                                if (below.isIn(BlockTags.LOGS) || below.isIn(BlockTags.LEAVES) || below.isAir()) continue;
                                feet++;
                                if (!bases.contains(BlockPos.asLong(x, y, z))) unrecorded++;
                            }
                        }
                }
        return String.format(Locale.ROOT, "STANDING (measured) %d recorded trees, %d whose base is no longer a log | %d trunk feet standing, %d with no record",
                recorded, gone, feet, unrecorded);
    }

    private static final int FOOT_SCAN = 96;

    /** main-thread time a players' snapshot took, measured, over the snapshots taken so far */
    public static String snapshots() {
        long n = FarTreePush.SNAPSHOTS.sum();
        return String.format(Locale.ROOT, "SNAPSHOT (measured) %d main-thread snapshots, %.1f us each on average; push worker %.2f ms in all",
                n, n == 0 ? 0 : FarTreePush.SNAPSHOT_NANOS.sum() / 1e3 / n, FarTreePush.BATCH_NANOS.sum() / 1e6);
    }

    private static void load(FarTreeTable table, int x0, int z0, int side) {
        for (int rx = x0 >> 5; rx <= (x0 + side - 1) >> 5; rx++)
            for (int rz = z0 >> 5; rz <= (z0 + side - 1) >> 5; rz++) table.loadNow(rx << 5, rz << 5);
    }
}

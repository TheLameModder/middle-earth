package net.sevenstars.middleearth.features.generation.worldfeatures.tree.far;

import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelSet;
import net.minecraft.world.ChunkRegion;
import net.minecraft.world.WorldAccess;
import net.sevenstars.middleearth.features.generation.dimension.DimensionRegistryME;

import java.util.Set;
import java.util.concurrent.atomic.LongAdder;

/**
 * Sums up each tree chunk generation places and hands the summary to the far tree table under the chunk its trunk
 * stands in. It reads the tree's own cells as TreeFeature marks them (trunk, crown and decorations), never the world
 * around it, and runs on the worldgen worker that placed the tree.
 */
public final class FarTreeRecorder {
    static final LongAdder TREES = new LongAdder(), NANOS = new LongAdder();

    private FarTreeRecorder() {
    }

    /** a generated tree's cells, just marked; trees from saplings and /place are not recorded */
    public static void placed(WorldAccess world, BlockBox box, Set<BlockPos> trunks, Set<BlockPos> decorations, VoxelSet cells) {
        if (!FarTrees.ENABLED || !(world instanceof ChunkRegion region) || trunks.isEmpty()) return;
        ServerWorld server = region.toServerWorld();
        if (server.getRegistryKey() != DimensionRegistryME.ME_WORLD_KEY) return;
        long start = System.nanoTime();
        BlockPos base = lowest(trunks);
        FarTreeSummary summary = summarise(base, box, trunks, decorations, cells, Registries.BLOCK.getRawId(world.getBlockState(base).getBlock()));
        if (summary != null) {
            FarTreeTable.of(server).record(base.getX() >> 4, base.getZ() >> 4, summary);
            TREES.increment();
        }
        NANOS.add(System.nanoTime() - start);
    }

    private static BlockPos lowest(Set<BlockPos> trunks) {
        BlockPos best = null;
        for (BlockPos p : trunks) if (best == null || p.getY() < best.getY()) best = p;
        return best;
    }

    // the crown is every marked cell that is neither trunk nor decoration; null for a tree with no crown
    static FarTreeSummary summarise(BlockPos base, BlockBox box, Set<BlockPos> trunks, Set<BlockPos> decorations, VoxelSet cells, int species) {
        int top = base.getY(), bottom = Integer.MAX_VALUE, count = 0;
        long sumX = 0, sumZ = 0;
        for (BlockPos p : trunks) top = Math.max(top, p.getY());
        BlockPos.Mutable at = new BlockPos.Mutable();
        int sx = box.getBlockCountX(), sy = box.getBlockCountY(), sz = box.getBlockCountZ();
        for (int x = 0; x < sx; x++)
            for (int y = 0; y < sy; y++)
                for (int z = 0; z < sz; z++) {
                    if (!cells.contains(x, y, z)) continue;
                    at.set(box.getMinX() + x, box.getMinY() + y, box.getMinZ() + z);
                    if (trunks.contains(at) || decorations.contains(at)) continue;
                    count++;
                    top = Math.max(top, at.getY());
                    bottom = Math.min(bottom, at.getY());
                    sumX += at.getX() - base.getX();
                    sumZ += at.getZ() - base.getZ();
                }
        if (count == 0) return null;
        int leanX = Math.round((float) sumX / count), leanZ = Math.round((float) sumZ / count);
        int radius = 0;
        for (int x = 0; x < sx; x++)
            for (int z = 0; z < sz; z++) {
                int dx = box.getMinX() + x - base.getX() - leanX, dz = box.getMinZ() + z - base.getZ() - leanZ;
                int r = (int) Math.ceil(Math.sqrt(dx * dx + dz * dz));
                if (r <= radius) continue;
                for (int y = 0; y < sy; y++)
                    if (cells.contains(x, y, z) && !trunks.contains(at.set(box.getMinX() + x, box.getMinY() + y, box.getMinZ() + z)) && !decorations.contains(at)) {
                        radius = r;
                        break;
                    }
            }
        return FarTreeSummary.of(base.getX() & 15, base.getZ() & 15, base.getY(), top - base.getY() + 1, bottom - base.getY(), radius, leanX, leanZ, species);
    }
}

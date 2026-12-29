package net.sevenstars.middleearth.features.generation.chunkgen;

import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.structure.StructurePiece;
import net.minecraft.structure.StructureStart;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.ChunkRegion;
import net.minecraft.world.Heightmap;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.gen.structure.Structure;
import net.sevenstars.middleearth.MiddleEarth;

import java.util.Map;

/**
 * Cave decoration (moss, vines, dripleaf pools, stone blobs) runs after structure pieces and grew into the Erebor
 * halls, holds and deeps. Features rooted underground near a piece of a no_geodes structure are skipped. Each region
 * remembers whether the chunks around its centre hold any such structure at all, so the usual answer, none, costs one
 * field read per feature.
 */
public final class HoldDecorationGuard {
    private static final TagKey<Structure> NO_GEODES = TagKey.of(RegistryKeys.STRUCTURE, Identifier.of(MiddleEarth.MOD_ID, "no_geodes"));
    // a moss patch spreads about 7 blocks from its root
    private static final int MARGIN = 8;

    /** Implemented on ChunkRegion: whether its centre's neighbourhood references a no_geodes structure. */
    public interface Cache {
        byte UNKNOWN = 0, NONE = 1, SOME = 2;

        byte middleearth$holdsNear();

        void middleearth$setHoldsNear(byte answer);
    }

    private HoldDecorationGuard() {
    }

    /** True when a feature rooted at origin must not generate. */
    public static boolean skip(StructureWorldAccess world, BlockPos origin) {
        if (!(world instanceof ChunkRegion region) || !underground(world, origin)) return false;
        ChunkPos center = region.getCenterPos();
        boolean inCenter = origin.getX() >> 4 == center.x && origin.getZ() >> 4 == center.z;
        // the chunks MARGIN around an origin in the centre chunk all lie in the 3x3 around it
        if (inCenter && noneAround(region, center)) return false;
        return nearHoldPiece(world, origin);
    }

    // the gates stand on the surface, where grass and trees still belong
    private static boolean underground(StructureWorldAccess world, BlockPos origin) {
        return origin.getY() < world.getTopY(Heightmap.Type.OCEAN_FLOOR_WG, origin.getX(), origin.getZ()) - 4;
    }

    private static boolean noneAround(ChunkRegion region, ChunkPos center) {
        Cache cache = (Cache) region;
        byte answer = cache.middleearth$holdsNear();
        if (answer == Cache.UNKNOWN) {
            answer = Cache.NONE;
            Registry<Structure> structures = region.getRegistryManager().getOrThrow(RegistryKeys.STRUCTURE);
            for (int dx = -1; dx <= 1 && answer == Cache.NONE; dx++)
                for (int dz = -1; dz <= 1 && answer == Cache.NONE; dz++)
                    if (referencesHold(region, structures, center.x + dx, center.z + dz)) answer = Cache.SOME;
            cache.middleearth$setHoldsNear(answer);
        }
        return answer == Cache.NONE;
    }

    private static boolean referencesHold(StructureWorldAccess world, Registry<Structure> structures, int chunkX, int chunkZ) {
        if (!world.isChunkLoaded(chunkX, chunkZ)) return false;
        for (Map.Entry<Structure, LongSet> entry : world.getChunk(chunkX, chunkZ).getStructureReferences().entrySet())
            if (!entry.getValue().isEmpty() && structures.getEntry(entry.getKey()).isIn(NO_GEODES)) return true;
        return false;
    }

    // Structure references cover every chunk a start reaches, so the origin's chunk and the chunks MARGIN away are enough
    private static boolean nearHoldPiece(StructureWorldAccess world, BlockPos origin) {
        Registry<Structure> structures = world.getRegistryManager().getOrThrow(RegistryKeys.STRUCTURE);
        int lastX = Integer.MIN_VALUE, lastZ = Integer.MIN_VALUE;
        for (int dx = -MARGIN; dx <= MARGIN; dx += MARGIN) {
            for (int dz = -MARGIN; dz <= MARGIN; dz += MARGIN) {
                int cx = (origin.getX() + dx) >> 4, cz = (origin.getZ() + dz) >> 4;
                if ((cx == lastX && cz == lastZ) || !world.isChunkLoaded(cx, cz)) continue;
                lastX = cx;
                lastZ = cz;
                for (Map.Entry<Structure, LongSet> entry : world.getChunk(cx, cz).getStructureReferences().entrySet()) {
                    if (entry.getValue().isEmpty() || !structures.getEntry(entry.getKey()).isIn(NO_GEODES)) continue;
                    if (startsNear(world, entry.getKey(), entry.getValue(), origin)) return true;
                }
            }
        }
        return false;
    }

    private static boolean startsNear(StructureWorldAccess world, Structure structure, LongSet startChunks, BlockPos origin) {
        for (LongIterator it = startChunks.iterator(); it.hasNext(); ) {
            long startChunk = it.nextLong();
            int sx = ChunkPos.getPackedX(startChunk), sz = ChunkPos.getPackedZ(startChunk);
            // a start further than the region reaches would throw
            if (!world.isChunkLoaded(sx, sz)) continue;
            StructureStart start = world.getChunk(sx, sz, ChunkStatus.STRUCTURE_STARTS).getStructureStart(structure);
            if (start == null || !start.hasChildren()) continue;
            for (StructurePiece piece : start.getChildren())
                if (withinMargin(piece.getBoundingBox(), origin)) return true;
        }
        return false;
    }

    // as BlockBox.expand(MARGIN).contains(origin), without the new box
    private static boolean withinMargin(BlockBox box, BlockPos origin) {
        return origin.getX() >= box.getMinX() - MARGIN && origin.getX() <= box.getMaxX() + MARGIN
                && origin.getY() >= box.getMinY() - MARGIN && origin.getY() <= box.getMaxY() + MARGIN
                && origin.getZ() >= box.getMinZ() - MARGIN && origin.getZ() <= box.getMaxZ() + MARGIN;
    }
}

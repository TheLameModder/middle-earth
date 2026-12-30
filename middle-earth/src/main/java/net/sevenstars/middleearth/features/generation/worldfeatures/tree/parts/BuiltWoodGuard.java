package net.sevenstars.middleearth.features.generation.worldfeatures.tree.parts;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.structure.StructurePiece;
import net.minecraft.structure.StructureStart;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.World;
import net.minecraft.world.gen.structure.Structure;
import net.sevenstars.middleearth.features.world.placed.PlacedBlocks;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;
import java.util.function.LongFunction;

/**
 * Keeps tree felling out of built things: refuses any block inside a placed structure piece, of any structure, and
 * any block a player or a settlement put down, so a mine's trestle or a log house's wall is never taken for a tree. Made for one fell on the server thread: each chunk's
 * piece boxes are read once and kept until the guard is dropped. Lookups never load a chunk; a chunk whose
 * structures can't be read without loading one is refused whole. So while a structure's origin chunk is unloaded,
 * nothing is felled in any chunk it reaches, trees on the ground above a big mine included; a plain axe still works.
 */
public final class BuiltWoodGuard implements BiPredicate<BlockPos, BlockState> {
    /** The piece boxes reaching one chunk; unknown when a chunk holding them isn't loaded. */
    public record ChunkBoxes(boolean known, List<BlockBox> boxes) {
        public static final ChunkBoxes UNKNOWN = new ChunkBoxes(false, List.of());
    }

    private final LongFunction<ChunkBoxes> lookup;
    @Nullable private final World placedIn;
    private final Long2ObjectMap<ChunkBoxes> read = new Long2ObjectOpenHashMap<>();

    public BuiltWoodGuard(ServerWorld world) {
        this.lookup = chunk -> boxesIn(world, chunk);
        this.placedIn = world;
    }

    /** With a given box source and no placed-block record, for tests. */
    public BuiltWoodGuard(LongFunction<ChunkBoxes> lookup) {
        this.lookup = lookup;
        this.placedIn = null;
    }

    @Override
    public boolean test(BlockPos pos, BlockState state) {
        return !refuses(pos);
    }

    public boolean refuses(BlockPos pos) {
        return inStructure(pos) || placedIn != null && PlacedBlocks.isPlaced(placedIn, pos);
    }

    private boolean inStructure(BlockPos pos) {
        long chunk = ChunkPos.toLong(ChunkSectionPos.getSectionCoord(pos.getX()), ChunkSectionPos.getSectionCoord(pos.getZ()));
        ChunkBoxes boxes = read.get(chunk);
        if (boxes == null) {
            boxes = lookup.apply(chunk);
            read.put(chunk, boxes);
        }
        if (!boxes.known()) return true;
        for (BlockBox box : boxes.boxes()) {
            if (box.contains(pos)) return true;
        }
        return false;
    }

    private static ChunkBoxes boxesIn(ServerWorld world, long chunk) {
        Chunk here = world.getChunk(ChunkPos.getPackedX(chunk), ChunkPos.getPackedZ(chunk), ChunkStatus.FULL, false);
        if (here == null) return ChunkBoxes.UNKNOWN;
        List<BlockBox> boxes = new ArrayList<>();
        for (Map.Entry<Structure, LongSet> refs : here.getStructureReferences().entrySet()) {
            for (long ref : refs.getValue()) {
                Chunk origin = world.getChunk(ChunkPos.getPackedX(ref), ChunkPos.getPackedZ(ref), ChunkStatus.STRUCTURE_STARTS, false);
                if (origin == null) return ChunkBoxes.UNKNOWN;
                StructureStart start = origin.getStructureStart(refs.getKey());
                if (start == null || !start.hasChildren()) continue;
                for (StructurePiece piece : start.getChildren()) boxes.add(piece.getBoundingBox());
            }
        }
        return new ChunkBoxes(true, boxes);
    }
}

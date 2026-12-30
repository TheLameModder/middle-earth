package net.sevenstars.middleearth.features.world.settlement;

import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.structure.StructureStart;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.gen.StructureAccessor;
import net.minecraft.world.gen.structure.Structure;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * Which settlement holds a spot, without loading a chunk. The spot's own chunk lists the structures that reach it;
 * each start is read only if its chunk is already loaded. A structure that can never have a settlement record
 * (a mineshaft, a ruin) is skipped whether or not its start is loaded. When a structure that can is still unloaded,
 * the answer is unknown, carrying the record saved under that structure and start, if there is one, as a likely
 * answer. Server thread only.
 */
public final class SettlementLookup {
    /** Known with a record, known with none, or not known until more chunks load (with a likely record, if any). */
    public record Result(boolean known, @Nullable SettlementRecord record, @Nullable SettlementRecord likely) {
        static final Result UNKNOWN = new Result(false, null, null);
        static final Result NONE = new Result(true, null, null);
    }

    /** One structure reference as seen from the spot: whether its start is loaded and what that tells. */
    record Reference(boolean startLoaded, boolean canHaveRecord, @Nullable SettlementRecord contains, @Nullable SettlementRecord byId) {}

    /** How long a nest waits between tries for an unknown settlement, and how many tries before it settles anyway. */
    public static final int WAIT_RETRY_TICKS = 20 * 10;
    public static final int WAIT_TRIES = 6;

    private SettlementLookup() {}

    /** A nest waits while the answer is unknown, for at most WAIT_TRIES failed tries. */
    public static boolean shouldWait(Result result, int failedTries) {
        return !result.known() && failedTries < WAIT_TRIES;
    }

    /** The record a nest settles its residents with: the known one, or once it stops waiting, the likely one. */
    public static @Nullable SettlementRecord settleWith(Result result) {
        return result.known() ? result.record() : result.likely();
    }

    public static Result at(ServerWorld world, BlockPos pos) {
        if (!world.isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4))
            return Result.UNKNOWN;
        StructureAccessor structures = world.getStructureAccessor();
        Registry<Structure> registry = world.getRegistryManager().getOrThrow(RegistryKeys.STRUCTURE);
        Result result = Result.NONE;
        for (Map.Entry<Structure, LongSet> entry : structures.getStructureReferences(pos).entrySet()) {
            Identifier structure = registry.getId(entry.getKey());
            LongIterator refs = entry.getValue().iterator();
            while (refs.hasNext()) {
                result = combine(result, reference(world, structures, pos, entry.getKey(), structure, new ChunkPos(refs.nextLong())));
                if (result.known() && result.record() != null)
                    return result;
            }
        }
        return result;
    }

    private static Reference reference(ServerWorld world, StructureAccessor structures, BlockPos pos, Structure structure,
                                       @Nullable Identifier id, ChunkPos startChunk) {
        boolean candidate = id != null && Settlements.canHaveRecord(world.getServer(), id);
        SettlementRecord byId = id == null ? null : Settlements.get(world, Settlements.idOf(world.getRegistryKey(), id, startChunk));
        if (!world.isChunkLoaded(startChunk.x, startChunk.z))
            return new Reference(false, candidate || byId != null, null, byId);
        StructureStart start = world.getChunk(startChunk.x, startChunk.z).getStructureStart(structure);
        boolean inside = start != null && start.hasChildren() && structures.structureContains(pos, start);
        return new Reference(true, candidate || byId != null, inside ? byId : null, byId);
    }

    /** Folds one reference into the answer so far. A loaded start that holds the spot with a record settles it. */
    static Result combine(Result sofar, Reference ref) {
        if (sofar.known() && sofar.record() != null)
            return sofar;
        if (ref.startLoaded())
            return ref.contains() != null ? new Result(true, ref.contains(), null) : sofar;
        if (!ref.canHaveRecord())
            return sofar;
        SettlementRecord likely = sofar.likely() != null ? sofar.likely() : ref.byId();
        return new Result(false, null, likely);
    }
}

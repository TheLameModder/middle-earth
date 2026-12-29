package net.sevenstars.middleearth.perf;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ChunkHolder;
import net.minecraft.server.world.ChunkLevels;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.WorldChunk;
import net.minecraft.world.chunk.WrapperProtoChunk;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.mixin.perf.ServerChunkLoadingManagerAccessor;

import java.util.List;

/**
 * A once-a-minute count of the chunk holders each world keeps, for finding what holds the heap: full chunks, proto
 * chunks by status, holders with nothing generated yet, the chunk sections those hold (all, and those with blocks in
 * them), the unloads queued and the chunks waiting on them (with their sections), the saves in flight, and the
 * lookahead tickets still short of a full chunk. The protos parked at carvers and initialize_light are split by why
 * they are still held. A walk of every holder on the server thread, for untimed diagnostic runs only: it costs a tick spike each minute. On with -Dmiddleearth.holderStats=true; off, nothing is registered.
 * Proto chunks are read while worldgen threads write them, so a walk that fails logs once and the stats stop.
 */
public final class HolderStats {
    public static final boolean ENABLED = PerfSettings.flag("holderStats", false);
    private static final int EVERY_TICKS = 1200;
    private static final List<ChunkStatus> STATUSES = ChunkStatus.createOrderedList();
    // the statuses half-built chunks pile up at, split by why they're still held
    private static final List<ChunkStatus> PARKED = List.of(ChunkStatus.CARVERS, ChunkStatus.INITIALIZE_LIGHT);
    private static final int WANTED = 0, AT_GOAL = 1, PAST_EDGE = 2, UNLOADING = 3, REASONS = 4;
    private static int ticks;
    private static boolean failed;

    private HolderStats() {
    }

    public static void register() {
        if (ENABLED) ServerTickEvents.END_SERVER_TICK.register(HolderStats::tick);
    }

    private static void tick(MinecraftServer server) {
        if (failed || ++ticks % EVERY_TICKS != 0) return;
        try {
            for (ServerWorld world : server.getWorlds())
                if (world.getChunkManager().chunkLoadingManager instanceof ServerChunkLoadingManagerAccessor manager)
                    MiddleEarth.LOGGER.logInfoMsg("[holderStats] " + world.getRegistryKey().getValue() + " " + describe(manager));
        } catch (RuntimeException e) {
            // a racing read of a chunk being generated: the counts are diagnostics, the server goes on without them
            failed = true;
            MiddleEarth.LOGGER.logError("[holderStats] stopped: a holder walk failed", e);
        }
    }

    /** One world's counts, as logged. */
    public static String describe(ServerChunkLoadingManagerAccessor manager) {
        long[] byStatus = new long[STATUSES.size()];
        Counts loaded = new Counts(), waiting = new Counts();
        long[][] parked = new long[PARKED.size()][REASONS];
        for (ChunkHolder holder : manager.middleearth$getChunkHolders().values()) {
            loaded.add(holder.getLatest(), byStatus);
            park(holder, false, parked);
        }
        for (ChunkHolder holder : manager.middleearth$getChunksToUnload().values()) {
            waiting.add(holder.getLatest(), null);
            park(holder, true, parked);
        }
        StringBuilder out = new StringBuilder("holders ").append(manager.middleearth$getChunkHolders().size())
                .append(": full ").append(loaded.full).append(", empty ").append(loaded.empty).append(", proto ").append(loaded.proto).append(" (lazy ").append(loaded.lazy).append("; ");
        for (int i = 0; i < byStatus.length; i++)
            if (byStatus[i] > 0) out.append(STATUSES.get(i).getId()).append('=').append(byStatus[i]).append(' ');
        if (out.charAt(out.length() - 1) == ' ') out.setLength(out.length() - 1);
        out.append("), sections in proto chunks ").append(loaded.protoSections).append(" (with blocks ").append(loaded.protoFilled)
                .append("), in full chunks ").append(loaded.fullSections).append(" (with blocks ").append(loaded.fullFilled)
                .append("); unload queue ").append(manager.middleearth$getUnloadTaskQueue().size())
                .append(", chunks waiting to unload ").append(manager.middleearth$getChunksToUnload().size())
                .append(" (sections ").append(waiting.protoSections + waiting.fullSections).append(')')
                .append("; saves in flight ").append(manager.middleearth$getChunksBeingSavedCount().get())
                .append("; lookahead tickets short of full ").append(ServerCounters.lookaheadPending());
        for (int i = 0; i < PARKED.size(); i++)
            out.append("; ").append(PARKED.get(i).getId()).append(" wanted ").append(parked[i][WANTED]).append(", at goal ").append(parked[i][AT_GOAL])
                    .append(", past edge ").append(parked[i][PAST_EDGE]).append(", unloading ").append(parked[i][UNLOADING]);
        return out.toString();
    }

    // a proto parked at carvers or initialize_light, counted under the first reason that holds: unloading (in the held
    // unload queue, whatever its level), past the edge (no longer loaded), wanted (its level asks for a later status),
    // or at its goal (the level asks for no more: a ring chunk kept for its neighbours)
    private static void park(ChunkHolder holder, boolean unloading, long[][] parked) {
        Chunk chunk = holder.getLatest();
        if (chunk == null || chunk instanceof WorldChunk || chunk instanceof WrapperProtoChunk) return;
        int at = PARKED.indexOf(chunk.getStatus());
        if (at < 0) return;
        int level = holder.getLevel();
        int reason;
        if (unloading) reason = UNLOADING;
        else if (!ChunkLevels.isAccessible(level)) reason = PAST_EDGE;
        else reason = ChunkLevels.getStatus(level).isLaterThan(chunk.getStatus()) ? WANTED : AT_GOAL;
        parked[at][reason]++;
    }

    private static final class Counts {
        long full, proto, empty, fullSections, fullFilled, protoSections, protoFilled, lazy;

        // a proto chunk wrapping a full one counts as full: it is the same chunk
        void add(Chunk chunk, long[] byStatus) {
            if (chunk == null) {
                empty++;
                return;
            }
            boolean isFull = chunk instanceof WorldChunk || chunk instanceof WrapperProtoChunk;
            // reading a lazy proto's sections would fill them: they're all empty until then
            if (!isFull && LazySections.pending(chunk)) {
                proto++;
                lazy++;
                protoSections += chunk.countVerticalSections();
                if (byStatus != null) byStatus[chunk.getStatus().getIndex()]++;
                return;
            }
            int filled = 0;
            ChunkSection[] sections = chunk.getSectionArray();
            for (ChunkSection section : sections) if (!section.isEmpty()) filled++;
            if (isFull) {
                full++;
                fullSections += sections.length;
                fullFilled += filled;
            } else {
                proto++;
                protoSections += sections.length;
                protoFilled += filled;
                if (byStatus != null) byStatus[chunk.getStatus().getIndex()]++;
            }
        }
    }
}

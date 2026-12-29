package net.sevenstars.middleearth.perf;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.server.world.ServerChunkManager;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.ChunkPos;

/**
 * Asks for a whole /forceload area at once, so the wait on its first chunk already has the rest queued (see
 * ForceloadPrefetchMixin). Server thread only: one area at a time, dropped when the command returns or the server stops.
 */
public final class ForceloadPrefetch {
    private ForceloadPrefetch() {
    }

    public static final int MAX_CHUNKS = 256;

    private static final LongArrayList asked = new LongArrayList();
    private static ServerChunkManager askedOf;

    /** Asks for every chunk from min to max (inclusive); refuses, returning false, past MAX_CHUNKS or while the server stops. */
    public static boolean ask(ServerWorld world, int minX, int minZ, int maxX, int maxZ) {
        release();
        if (ServerStop.stopping(world.getServer()) || (long) (maxX - minX + 1) * (maxZ - minZ + 1) > MAX_CHUNKS) return false;
        ServerChunkManager chunks = world.getChunkManager();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                chunks.addTicket(GenTraffic.PREFETCH, new ChunkPos(x, z), 0);
                asked.add(ChunkPos.toLong(x, z));
            }
        }
        askedOf = chunks;
        return true;
    }

    public static void release() {
        if (askedOf != null) {
            for (int i = 0; i < asked.size(); i++) askedOf.removeTicket(GenTraffic.PREFETCH, new ChunkPos(asked.getLong(i)), 0);
        }
        forget();
    }

    /** On server stop: the world is gone, so only the references are dropped. */
    public static void forget() {
        asked.clear();
        askedOf = null;
    }
}

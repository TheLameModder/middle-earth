package net.sevenstars.middleearth.perf;

import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import net.minecraft.server.world.ServerChunkLoadingManager;
import net.minecraft.world.poi.PointOfInterestStorage;

/**
 * Which unloaded chunks' points-of-interest sections leave memory, per world: the most recently unloaded ones stay
 * (players walking back, villagers searching nearby land), the oldest beyond that go once their sections are saved.
 * A chunk loaded again is simply forgotten again the next time it unloads. Runs on the server thread only.
 * -Dmiddleearth.poiRetainChunks=N (default 8192 per world; 0 keeps vanilla's behaviour).
 */
public final class PoiRetention {
    private static final int RETAIN = PerfSettings.number("poiRetainChunks", 8192);
    // chunks looked at per tick, so a large unload never costs a tick more than a fraction of a millisecond
    private static final int PER_TICK = 64;

    private final LongLinkedOpenHashSet unloaded = new LongLinkedOpenHashSet();
    private long forgotten;

    /** A chunk left the world (its holder is unloading); its sections may leave later. */
    public void unloading(long chunk) {
        if (RETAIN > 0) unloaded.addAndMoveToLast(chunk);
    }

    /** From the end of the chunk manager's tick. */
    public void tick(ServerChunkLoadingManager manager, PointOfInterestStorage poi) {
        RegionStorageMemory memory = (RegionStorageMemory) poi;
        for (int n = 0; n < PER_TICK && unloaded.size() > RETAIN; n++) {
            long chunk = unloaded.removeFirstLong();
            // loaded again (or still on its way out): it comes back here when it unloads
            if (manager.getCurrentChunkHolder(chunk) != null) continue;
            switch (memory.middleearth$forget(chunk)) {
                case FORGOTTEN -> forgotten++;
                case UNSAVED, LOADING -> unloaded.addAndMoveToLast(chunk);
                case NOT_LOADED, IN_USE -> {
                    // nothing to drop, or kept as vanilla keeps it
                }
            }
        }
    }

    public int queued() {
        return unloaded.size();
    }

    public long forgotten() {
        return forgotten;
    }
}

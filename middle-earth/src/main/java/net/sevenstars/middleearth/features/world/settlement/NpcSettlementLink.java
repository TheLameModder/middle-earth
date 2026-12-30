package net.sevenstars.middleearth.features.world.settlement;

import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.UUID;

/**
 * Which settlement an NPC belongs to, from the settlement holding its home block. Looked up from the NPC's own tick
 * when the home block changes and then every 5 minutes, each NPC on its own phase of that cycle so a town loaded
 * together doesn't recheck on one tick. Never loads a chunk: when the home chunk or a structure start it refers to
 * isn't loaded, it tries again after 10 seconds (see SettlementLookup). Server thread only.
 */
public final class NpcSettlementLink {
    static final int RECHECK_TICKS = 20 * 60 * 5;
    static final int UNLOADED_RETRY_TICKS = 20 * 10;

    private @Nullable BlockPos home;
    private @Nullable UUID settlement;
    private long nextCheck = Long.MIN_VALUE;

    public @Nullable UUID settlement() {
        return settlement;
    }

    public void tick(ServerWorld world, @Nullable BlockPos hostPos, int entityId) {
        long now = world.getTime();
        boolean moved = !Objects.equals(home, hostPos);
        if (!moved && now < nextCheck)
            return;
        home = hostPos == null ? null : hostPos.toImmutable();
        if (home == null) {
            settlement = null;
            nextCheck = nextRecheck(now, entityId);
            return;
        }
        SettlementLookup.Result result = SettlementLookup.at(world, home);
        if (!result.known()) {
            // A new home's settlement isn't known yet; the old one no longer applies
            if (moved)
                settlement = null;
            nextCheck = now + UNLOADED_RETRY_TICKS;
            return;
        }
        settlement = result.record() == null ? null : result.record().id();
        nextCheck = nextRecheck(now, entityId);
    }

    // The next tick after now on this NPC's own phase of the recheck cycle
    static long nextRecheck(long now, int entityId) {
        long phase = Math.floorMod(entityId, RECHECK_TICKS);
        return now + RECHECK_TICKS - Math.floorMod(now - phase, (long) RECHECK_TICKS);
    }
}

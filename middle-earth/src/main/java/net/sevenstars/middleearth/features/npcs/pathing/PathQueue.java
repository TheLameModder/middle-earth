package net.sevenstars.middleearth.features.npcs.pathing;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.MinecraftServer;
import net.sevenstars.middleearth.features.npcs.NpcEntity;
import net.sevenstars.middleearth.features.npcs.ai.NpcDetail;
import net.sevenstars.middleearth.features.world.performance.Performance;
import net.sevenstars.middleearth.features.world.performance.WorldProfiler;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The shared path queue. Everyday NPC path searches (routine walks, strolls and travel, bed walks, forage and hunt
 * roaming) ask take() first, and only the preset's path starts per tick go ahead, server-wide. Every NPC search counts
 * toward that total, but combat, fleeing, raids, prison and re-routing a walked path never ask, so they never wait.
 * A refused NPC is remembered for a few seconds, and while any are waiting half of each tick's starts are kept for them.
 * A quarter of each tick's starts is also kept for NPCs at full detail (near a viewer) until they have used it, so the
 * walks a player can see start first; a near NPC only waits behind near waiters, a far one only behind far waiters.
 * An NPC refused five times running gets the next start whatever the count, up to a quarter of the cap a tick on top, so
 * waits are bounded rather than guaranteed (a hundred overdue NPCs on Low drain in about five seconds) and a waking town
 * doesn't spike.
 */
public final class PathQueue {
    private static final Ledger SHARED = new Ledger();

    private PathQueue() {}

    public static void register() {
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> SHARED.clear());
    }

    /** True if this NPC may start an everyday path search now; a refusal means try again on a later think, never "unreachable". */
    public static boolean take(MobEntity npc) {
        MinecraftServer server = npc.getEntityWorld().getServer();
        if (server == null)
            return true;
        boolean near = !(npc instanceof NpcEntity npcEntity) || npcEntity.getDetail() == NpcDetail.Band.FULL;
        int overdueBefore = SHARED.overdueStarts(server.getTicks());
        boolean granted = SHARED.take(npc.getUuid(), server.getTicks(), Performance.current().pathStartsPerTick, near);
        if (!granted)
            WorldProfiler.countRefusedPath();
        else if (SHARED.overdueStarts(server.getTicks()) > overdueBefore)
            WorldProfiler.countOverdueStart();
        else if (npc.getNavigation() instanceof NpcNavigation navigation)
            navigation.prepaidTick = server.getTicks();
        return granted;
    }

    /** Called by every NPC path search; the first search after a granted take() was already counted by it. */
    static void countSearch(NpcNavigation navigation, MobEntity npc) {
        MinecraftServer server = npc.getEntityWorld().getServer();
        if (server == null)
            return;
        if (navigation.prepaidTick == server.getTicks()) {
            navigation.prepaidTick = -1;
            return;
        }
        SHARED.count(server.getTicks());
    }

    /** The queue's counting, apart from entities so tests can drive it. */
    public static final class Ledger {
        public static final int WAIT_MEMORY_TICKS = 60;
        public static final int STARVE_LIMIT = 5;
        // Long enough for five refusals a reduced-detail think apart
        private static final int STARVE_MEMORY_TICKS = 2 * STARVE_LIMIT * NpcDetail.SLOW_THINK_TICKS;

        private final Map<UUID, Integer> waiting = new HashMap<>();
        private final Set<UUID> nearWaiting = new HashSet<>();
        private final Object2IntOpenHashMap<UUID> refusals = new Object2IntOpenHashMap<>();
        private final Object2IntOpenHashMap<UUID> refusedAt = new Object2IntOpenHashMap<>();
        private int tick = Integer.MIN_VALUE;
        private int used = 0;
        private int waiterStarts = 0;
        private int nearStarts = 0;
        private int overdueStarts = 0;

        public boolean take(UUID id, int now, int cap) {
            return take(id, now, cap, true);
        }

        public boolean take(UUID id, int now, int cap, boolean near) {
            refresh(now);
            Integer waitedSince = waiting.get(id);
            boolean waitersAhead = near ? !nearWaiting.isEmpty() : waiting.size() > nearWaiting.size();
            int kept = waitersAhead ? Math.max(0, (cap + 1) / 2 - waiterStarts) : 0;
            int keptForNear = near ? 0 : Math.max(0, (cap + 3) / 4 - nearStarts);
            boolean normal = waitedSince != null ? used < cap - keptForNear : used < cap - kept - keptForNear;
            boolean overdue = !normal && refusals.getInt(id) >= STARVE_LIMIT && overdueStarts < (cap + 3) / 4;
            boolean granted = normal || overdue;
            if (granted) {
                used++;
                if (near)
                    nearStarts++;
                if (overdue)
                    overdueStarts++;
                refusals.removeInt(id);
                refusedAt.removeInt(id);
                if (waitedSince != null) {
                    waiterStarts++;
                    waiting.remove(id);
                    nearWaiting.remove(id);
                }
            } else {
                refusals.addTo(id, 1);
                refusedAt.put(id, now);
                if (waitedSince == null) {
                    waiting.put(id, now);
                    if (near)
                        nearWaiting.add(id);
                }
            }
            return granted;
        }

        public void count(int now) {
            refresh(now);
            used++;
        }

        public int overdueStarts(int now) {
            refresh(now);
            return overdueStarts;
        }

        public int used(int now) {
            refresh(now);
            return used;
        }

        public boolean isWaiting(UUID id) {
            return waiting.containsKey(id);
        }

        public void clear() {
            waiting.clear();
            nearWaiting.clear();
            refusals.clear();
            refusedAt.clear();
            tick = Integer.MIN_VALUE;
            used = 0;
            waiterStarts = 0;
            nearStarts = 0;
            overdueStarts = 0;
        }

        private void refresh(int now) {
            if (now == tick)
                return;
            tick = now;
            used = 0;
            waiterStarts = 0;
            nearStarts = 0;
            overdueStarts = 0;
            waiting.values().removeIf(since -> now - since > WAIT_MEMORY_TICKS);
            nearWaiting.retainAll(waiting.keySet());
            if (!refusedAt.isEmpty()) {
                refusedAt.object2IntEntrySet().removeIf(entry -> now - entry.getIntValue() > STARVE_MEMORY_TICKS);
                refusals.keySet().retainAll(refusedAt.keySet());
            }
        }
    }
}

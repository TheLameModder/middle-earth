package net.sevenstars.middleearth.perf;

import it.unimi.dsi.fastutil.HashCommon;
import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Util;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.chunk.light.LevelPropagator;
import net.sevenstars.middleearth.mixin.perf.ChunkLevelManagerAccessor;
import net.sevenstars.middleearth.mixin.perf.LevelPropagatorAccessor;
import net.sevenstars.middleearth.mixin.perf.MinecraftServerTickAccessor;
import net.sevenstars.middleearth.mixin.perf.ReentrantThreadExecutorAccessor;
import net.sevenstars.middleearth.mixin.perf.ServerChunkManagerAccessor;
import net.sevenstars.middleearth.mixin.perf.ThreadExecutorAccessor;

/**
 * What the stopping server's task loop is doing, for the line ShutdownTaskBound logs: each clause of vanilla's "keep
 * running tasks" test (tasks running, whether a task just ran, both tick deadlines), how many chunk passes ran since the
 * last line and what they changed, the loaders they scheduled, which queue the tasks came from, the ticket-level
 * propagators' pending updates (a hash of the whole set shows a set that repeats), and the generation steps still held.
 * Counting is on only while the server stops; otherwise each counted call reads one field. Every counter is written and
 * read by the server thread.
 */
public final class StopDiagnostics {
    private static final int POSITIONS = 10;

    private static boolean on;
    private static long passes, passesChanged, holderMapChanged, loaders, tasks, chunkTasks;
    private static long windowStart, handoffsAtStart, ticketChangesAtStart;

    private StopDiagnostics() {
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> begin());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> on = false);
    }

    private static void begin() {
        on = true;
        ShutdownTaskBound.reset();
        window(System.nanoTime());
    }

    private static void window(long now) {
        passes = passesChanged = holderMapChanged = loaders = tasks = chunkTasks = 0;
        windowStart = now;
        handoffsAtStart = ServerCounters.handoffCount();
        ticketChangesAtStart = ServerCounters.ticketChangeCount();
    }

    public static boolean on() {
        return on;
    }

    /** One chunk pass ran; changed is what it returned. */
    public static void pass(boolean changed) {
        passes++;
        if (changed) passesChanged++;
    }

    public static void holderMap(boolean changed) {
        if (changed) holderMapChanged++;
    }

    /** A pass is about to schedule this many loaders. */
    public static void loaders(int count) {
        loaders += count;
    }

    /** The task loop ran a task; chunk is whether it came from a world's chunk queue rather than the server's own. */
    public static void task(boolean chunk) {
        tasks++;
        if (chunk) chunkTasks++;
    }

    /** The line for a bounded return; starts a new counting window. */
    public static String describe(MinecraftServer server) {
        long now = System.nanoTime();
        double seconds = Math.max(0.001, (now - windowStart) / 1e9);
        long tickNow = Util.getMeasuringTimeNano();
        MinecraftServerTickAccessor tick = (MinecraftServerTickAccessor) server;
        StringBuilder out = new StringBuilder()
                .append("runningTasks ").append(((ReentrantThreadExecutorAccessor) server).middleearth$runningTasks())
                .append(", executionsInProgress ").append(((ThreadExecutorAccessor) server).middleearth$executionsInProgress())
                .append(", hasJustExecutedTask ").append(tick.middleearth$hasJustExecutedTask())
                .append(", tick end in ").append((tick.middleearth$tickEndTimeNanos() - tickNow) / 1_000_000L).append(" ms")
                .append(", tick start in ").append((tick.middleearth$tickStartTimeNanos() - tickNow) / 1_000_000L).append(" ms")
                .append("; chunk passes ").append(Math.round(passes / seconds)).append("/s (changed ").append(passesChanged)
                .append(", holder map changed ").append(holderMapChanged)
                .append(", ticket levels changed ").append(ServerCounters.ticketChangeCount() - ticketChangesAtStart)
                .append(", loaders ").append(passes == 0 ? 0 : loaders / passes).append(" a pass)")
                .append(", tasks ").append(tasks).append(" (chunk queue ").append(chunkTasks).append(", server queue ").append(tasks - chunkTasks)
                .append(", chunk hand-offs ").append(ServerCounters.handoffCount() - handoffsAtStart).append(')');
        long set = 0;
        for (ServerWorld world : server.getWorlds()) {
            ChunkLevelManagerAccessor levels = (ChunkLevelManagerAccessor) ((ServerChunkManagerAccessor) world.getChunkManager()).middleearth$getLevelManager();
            out.append("; ").append(world.getRegistryKey().getValue()).append(':');
            set = propagator(out, " ticket", levels.middleearth$getTicketPropagator(), set);
            set = propagator(out, ", simulation", levels.middleearth$getSimulationPropagator(), set);
        }
        out.append("; pending set ").append(Long.toHexString(set)).append("; generation: ").append(GenTraffic.describeAll());
        window(now);
        return out.toString();
    }

    // its pending count and first positions (current level -> pending level); folds every pending entry into set
    private static long propagator(StringBuilder out, String name, LevelPropagator propagator, long set) {
        LevelPropagatorAccessor p = (LevelPropagatorAccessor) propagator;
        Long2ByteMap pending = p.middleearth$getPendingUpdates();
        out.append(name).append(" pending ").append(pending.size()).append(" [");
        int shown = 0;
        for (Long2ByteMap.Entry e : pending.long2ByteEntrySet()) {
            long pos = e.getLongKey();
            set ^= HashCommon.mix(pos * 31 + e.getByteValue());
            if (shown++ >= POSITIONS) continue;
            out.append(shown == 1 ? "" : " ").append(ChunkPos.getPackedX(pos)).append(',').append(ChunkPos.getPackedZ(pos))
                    .append(' ').append(p.middleearth$getLevel(pos)).append("->").append(e.getByteValue());
        }
        out.append(']');
        return set;
    }
}

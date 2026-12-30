package net.sevenstars.middleearth.test;

import com.mojang.authlib.GameProfile;
import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ChunkHolder;
import net.minecraft.server.world.ChunkLevelManager;
import net.minecraft.server.world.ChunkTicketManager;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.world.chunk.light.LevelPropagator;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.perf.ChunkDistanceLimit;
import net.sevenstars.middleearth.perf.ForceloadPrefetch;
import net.sevenstars.middleearth.perf.GenTraffic;
import net.sevenstars.middleearth.perf.SaveLanes;
import net.sevenstars.middleearth.perf.ServerStop;
import net.sevenstars.middleearth.perf.ServerThreadCheck;
import net.sevenstars.middleearth.perf.UnloadPacing;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The server stop: once stopping, none of our pacing acts (no unload pacing, no arrival or prefetch tickets, no save
 * lane hold). A level manager of its own, with 100 players crossing chunk borders and then all leaving in one tick
 * as the bench's bots do, has both player-distance trackers settle within a step bound and end empty, with the capped
 * one never keeping a distance past its cap, also across a narrowed and widened view distance. In strict runs a
 * player entering tracking off the server thread throws.
 */
public class ShutdownPathTests {
    private static final int PLAYERS = 100;
    private static final int ROUNDS = 20;
    private static final int AREA = 200;
    private static final int VIEW = 12;
    // a tracker step per node a changed source covers, ten times over
    private static final int STEP_SLACK = 10;

    @GameTest
    public void stoppingLeavesTheStopToVanilla(TestContext context) {
        ServerWorld world = context.getWorld();
        // over its ceiling, so a running lane timer would hold generation
        new UnloadPacing(8).startDrain(1_000_000, UnloadPacing.VANILLA_BACKLOG, true);
        ServerStop.forceForTests(true);
        try {
            context.assertTrue(!UnloadPacing.paces(world.getServer(), false), "unloads are still paced while stopping");
            context.assertTrue(!GenTraffic.preloadArrival(world, BlockPos.ORIGIN), "an arrival ticket was added while stopping");
            context.assertTrue(!ForceloadPrefetch.ask(world, 0, 0, 1, 1), "prefetch tickets were added while stopping");
            boolean heldBefore = SaveLanes.unloadQueueHeld();
            SaveLanes.step();
            context.assertTrue(SaveLanes.unloadQueueHeld() == heldBefore, "a save-lane step ran while stopping");
        } finally {
            ServerStop.forceForTests(false);
        }
        context.assertTrue(UnloadPacing.paces(world.getServer(), false) == UnloadPacing.ENABLED, "pacing did not come back after the stop check");
        context.complete();
    }

    @GameTest(maxTicks = 400)
    public void trackersSettleWhenEveryoneLeavesAtOnce(TestContext context) throws ReflectiveOperationException {
        Isolated levels = new Isolated();
        levels.watch(VIEW);
        LevelPropagator spawning = tracker(levels, "distanceFromNearestPlayerTracker");
        LevelPropagator view = tracker(levels, "nearbyChunkTicketUpdater");
        context.assertTrue(!(spawning instanceof ChunkDistanceLimit) && view instanceof ChunkDistanceLimit,
                "the distance cap is on the wrong tracker");
        Method apply = LevelPropagator.class.getDeclaredMethod("applyPendingUpdates", int.class);
        apply.setAccessible(true);
        Random random = new Random(5);
        ServerPlayerEntity[] players = new ServerPlayerEntity[PLAYERS];
        ChunkPos[] at = new ChunkPos[PLAYERS];
        for (int i = 0; i < PLAYERS; i++) {
            players[i] = FakePlayer.get(context.getWorld(), new GameProfile(new UUID(0x5eedL, i), "tracker" + i));
            at[i] = new ChunkPos(random.nextInt(AREA) - AREA / 2, random.nextInt(AREA) - AREA / 2);
            levels.handleChunkEnter(section(at[i]), players[i]);
        }
        StringBuilder steps = new StringBuilder("[shutdown] tracker steps (spawning/view, bound):");
        settle(context, apply, spawning, view, PLAYERS, "players arriving", steps);
        for (int round = 0; round < ROUNDS; round++) {
            for (int i = 0; i < PLAYERS; i++) {
                ChunkPos next = new ChunkPos(at[i].x + random.nextInt(3) - 1, at[i].z + random.nextInt(3) - 1);
                levels.handleChunkLeave(section(at[i]), players[i]);
                levels.handleChunkEnter(section(next), players[i]);
                at[i] = next;
            }
            settle(context, apply, spawning, view, 2 * PLAYERS, "round " + round, steps);
        }
        // a smaller view distance keeps nothing past its new cap
        levels.watch(VIEW - 4);
        settle(context, apply, spawning, view, PLAYERS, "view distance narrowed", steps);
        levels.watch(VIEW);
        settle(context, apply, spawning, view, PLAYERS, "view distance widened again", steps);
        // the bench's finish(): PlayerManager.remove for every bot in one tick, which reaches handleChunkLeave for each;
        // the stop's updateChunks then runs each tracker's applyPendingUpdates, as settle does here
        for (int i = 0; i < PLAYERS; i++) levels.handleChunkLeave(section(at[i]), players[i]);
        settle(context, apply, spawning, view, PLAYERS, "everyone leaving in one tick", steps);
        MiddleEarth.LOGGER.logInfoMsg(steps.toString());
        context.assertTrue(distances(spawning).isEmpty() && distances(view).isEmpty(),
                "distances are left after every player left: spawning " + leftOver(distances(spawning)) + ", view " + leftOver(distances(view)));

        if (ServerThreadCheck.ON) {
            AtomicReference<Throwable> thrown = new AtomicReference<>();
            Thread other = new Thread(() -> {
                try {
                    levels.handleChunkEnter(section(new ChunkPos(0, 0)), players[0]);
                } catch (IllegalStateException e) {
                    thrown.set(e);
                }
            }, "ME tracker thread test");
            other.start();
            try {
                other.join();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            context.assertTrue(thrown.get() != null, "a player entered tracking off the server thread without a throw");
        }
        context.complete();
    }

    // settles both trackers within the bound and notes the steps each took; only the first round and the last phases are noted
    private static void settle(TestContext context, Method apply, LevelPropagator spawning, LevelPropagator view, int changes, String when,
                               StringBuilder steps) throws ReflectiveOperationException {
        boolean note = !when.startsWith("round ") || when.equals("round 0");
        if (note) steps.append(" [").append(when).append(": ");
        for (LevelPropagator tracker : new LevelPropagator[]{spawning, view}) {
            int radius = tracker instanceof ChunkDistanceLimit limited ? limited.middleearth$limit() : SPAWN_RADIUS;
            int budget = STEP_SLACK * changes * (2 * radius + 1) * (2 * radius + 1);
            int left = (int) apply.invoke(tracker, budget);
            context.assertTrue(left > 0 && tracker.getPendingUpdateCount() == 0,
                    when + ": a tracker did not settle in " + budget + " steps (" + tracker.getPendingUpdateCount() + " pending)");
            if (note) steps.append(budget - left).append(tracker == spawning ? "/" : ", bound " + budget + "]");
            if (tracker instanceof ChunkDistanceLimit limited) {
                for (Long2ByteMap.Entry e : distances(tracker).long2ByteEntrySet())
                    context.assertTrue(e.getByteValue() <= limited.middleearth$limit(), when + ": a distance past the cap was kept at " + new ChunkPos(e.getLongKey()));
            }
        }
    }

    // the spawning tracker's reach in chunks (vanilla's)
    private static final int SPAWN_RADIUS = 8;

    private static LevelPropagator tracker(ChunkLevelManager levels, String field) throws ReflectiveOperationException {
        Field f = ChunkLevelManager.class.getDeclaredField(field);
        f.setAccessible(true);
        return (LevelPropagator) f.get(levels);
    }

    private static Long2ByteMap distances(LevelPropagator tracker) {
        return ((ChunkDistanceLimit.Distances) tracker).middleearth$distances();
    }

    // the size and a few entries, for the failure message
    private static String leftOver(Long2ByteMap map) {
        StringBuilder out = new StringBuilder().append(map.size());
        int shown = 0;
        for (Long2ByteMap.Entry e : map.long2ByteEntrySet()) {
            if (shown++ == 4) break;
            out.append(' ').append(new ChunkPos(e.getLongKey())).append('=').append(e.getByteValue());
        }
        return out.toString();
    }

    private static ChunkSectionPos section(ChunkPos pos) {
        return ChunkSectionPos.from(pos, 0);
    }

    // a level manager with no world behind it: no chunk holders, tasks run at once
    private static final class Isolated extends ChunkLevelManager {
        Isolated() {
            super(new ChunkTicketManager(), Runnable::run, Runnable::run);
        }

        void watch(int distance) {
            setWatchDistance(distance);
        }

        @Override
        protected boolean isUnloaded(long pos) {
            return false;
        }

        @Override
        protected ChunkHolder getChunkHolder(long pos) {
            return null;
        }

        @Override
        protected ChunkHolder setLevel(long pos, int level, ChunkHolder holder, int oldLevel) {
            return holder;
        }
    }
}

package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.pathing.Path;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.GameMode;
import net.sevenstars.middleearth.entity.EntitiesME;
import net.sevenstars.middleearth.features.npcs.NpcEntity;
import net.sevenstars.middleearth.features.npcs.ai.NpcDetail;
import net.sevenstars.middleearth.features.npcs.ai.NpcDetail.Band;
import net.sevenstars.middleearth.features.npcs.pathing.NpcNavigation;
import net.sevenstars.middleearth.features.npcs.pathing.PathQueue;
import net.sevenstars.middleearth.features.world.settlement.SettlementDays;
import net.sevenstars.middleearth.features.world.settlement.SettlementRecord;
import net.sevenstars.middleearth.features.world.settlement.SettlementType;
import net.sevenstars.middleearth.features.world.performance.Performance;
import net.sevenstars.middleearth.features.world.performance.PerformancePreset;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.locks.LockSupport;

/** NPC detail by distance and view range, spectators as viewers, waking for a nearby enemy, cue pacing, and the shared path queue. */
public class NpcLoadTests {
    // The test server never sets a view distance, so this one stands in while the live numbers are read
    private static final int TEST_VIEW_CHUNKS = 10;

    @GameTest
    public void bandsFollowThePreset(TestContext context) {
        PerformancePreset standard = PerformancePreset.STANDARD;
        int held = NpcDetail.heldEdge(standard, 128);
        context.assertEquals(144, held, "held starts 16 past an 8-chunk view");
        context.assertEquals(Band.FULL, NpcDetail.byDistance(64 * 64, standard, held), "full detail out to 64");
        context.assertEquals(Band.REDUCED, NpcDetail.byDistance(64.1 * 64.1, standard, held), "reduced past 64");
        context.assertEquals(Band.REDUCED, NpcDetail.byDistance(144 * 144, standard, held), "reduced out to 144");
        context.assertEquals(Band.HELD, NpcDetail.byDistance(144.1 * 144.1, standard, held), "held past 144");
        context.assertEquals(Band.HELD, NpcDetail.byDistance(Double.MAX_VALUE, standard, held), "held with no player at all");
        context.assertEquals(Band.REDUCED, NpcDetail.byDistance(50 * 50, PerformancePreset.LOW, held), "Low: reduced past 48");
        context.assertEquals(Band.FULL, NpcDetail.byDistance(90 * 90, PerformancePreset.HIGH, held), "High: full out to 96");
        context.complete();
    }

    // Whatever the preset, view distance or broadcast percentage, nobody in view sees an NPC held
    @GameTest
    public void neverHeldInsideView(TestContext context) {
        for (PerformancePreset preset : PerformancePreset.values()) {
            context.assertTrue(NpcDetail.fullEdge(preset) >= NpcDetail.INTERACTION_REACH, preset + ": trading is always at full detail");
            for (int chunks = 2; chunks <= 32; chunks++) {
                for (int percent = 50; percent <= 500; percent += 50) {
                    int view = NpcDetail.viewBlocks(NpcDetail.TRACKING_CHUNKS * 16 * percent / 100, chunks);
                    int held = NpcDetail.heldEdge(preset, view);
                    context.assertTrue(held >= view + NpcDetail.HELD_MARGIN, preset + " at " + chunks + " chunks, " + percent + "%: held inside view");
                    context.assertTrue(NpcDetail.byDistance((double) view * view, preset, held) != Band.HELD, preset + ": an npc at the view edge is held");
                }
            }
        }
        context.assertEquals(NpcDetail.TRACKING_CHUNKS, EntitiesME.NPC.getMaxTrackDistance(), "npcs are tracked to 8 chunks");
        PlayerManager players = context.getWorld().getServer().getPlayerManager();
        int was = players.getViewDistance();
        players.setViewDistance(TEST_VIEW_CHUNKS);
        try {
            int live = NpcDetail.viewBlocks(context.getWorld().getServer());
            context.assertTrue(live > 0 && live <= NpcDetail.TRACKING_CHUNKS * 16 * 5 && live <= players.getViewDistance() * 16,
                    "the live server's npc view distance follows tracking and view distance: " + live);
            context.assertTrue(NpcDetail.heldEdge(Performance.current(), context.getWorld().getServer()) >= live + NpcDetail.HELD_MARGIN, "and nothing in it is held");
        } finally {
            players.setViewDistance(was);
        }
        context.complete();
    }

    // Tracking is horizontal, so a player on a ridge 100 blocks above a village 110 blocks off still sees it
    @GameTest
    public void distancesAreHorizontal(TestContext context) {
        PlayerEntity ridge = context.createMockPlayer(GameMode.SURVIVAL);
        ridge.setPosition(110, 164, 0);
        double squared = NpcDetail.nearestSquared(0, 0, List.of(ridge));
        context.assertEquals(110.0 * 110.0, squared, "height doesn't count");
        context.assertEquals(Band.REDUCED, NpcDetail.byDistance(squared, PerformancePreset.STANDARD, NpcDetail.heldEdge(PerformancePreset.STANDARD, 128)), "so the village isn't held");
        context.complete();
    }

    // A town whose centre isn't ticking has no live residents, so it isn't attended even with a player at the centre
    @GameTest(maxTicks = 20)
    public void aTownOutsideTickingChunksIsNotAttended(TestContext context) {
        BlockPos centre = new BlockPos(2_000_000, 64, 2_000_000);
        ServerPlayerEntity player = context.createMockCreativeServerPlayerInWorld();
        player.refreshPositionAndAngles(centre, 0, 0);
        context.assertTrue(!context.getWorld().shouldTickEntityAt(centre), "the far centre's chunk isn't ticking yet");
        SettlementRecord record = new SettlementRecord(UUID.randomUUID(), Identifier.of("middle-earth", "gundabad_camp"), Identifier.of("middle-earth", "gundabad_camp"),
                "Test", Identifier.of("middle-earth", "hobgoblin_tribes.gundabad"), SettlementType.Kind.SETTLEMENT, 1, centre, Map.of(), false);
        context.assertTrue(!SettlementDays.isAttended(context.getWorld(), record), "a player at a non-ticking centre doesn't attend it");
        MockPlayers.logOut(context, player);
        context.complete();
    }

    // A cue rolled once per think, scaled to the ticks the think covers, comes as often per second at any think rate
    @GameTest
    public void cuesKeepPaceAtSlowerThinks(TestContext context) {
        int ticks = 4_000_000;
        for (int oneIn : new int[] {3, 4, 12, 40}) {
            double full = cueRate(new Random(1), oneIn, 10, 0, ticks);
            double reduced = cueRate(new Random(2), oneIn, 16, 9, ticks);
            context.assertTrue(Math.abs(reduced - full) <= full * 0.05, "one in " + oneIn + ": " + reduced + " a tick at reduced against " + full + " at full");
        }
        context.complete();
    }

    @GameTest
    public void exceptionsAndLeadersDecideFirst(TestContext context) {
        PerformancePreset standard = PerformancePreset.STANDARD;
        int held = NpcDetail.heldEdge(standard, 128);
        context.assertEquals(Band.FULL, NpcDetail.choose(500 * 500, standard, held, true, null), "a fight is full detail anywhere");
        context.assertEquals(Band.FULL, NpcDetail.choose(500 * 500, standard, held, true, Band.HELD), "an exception beats the leader's band");
        context.assertEquals(Band.REDUCED, NpcDetail.choose(10 * 10, standard, held, false, Band.REDUCED), "a follower keeps to its leader's band");
        context.assertEquals(Band.HELD, NpcDetail.choose(10 * 10, standard, held, false, Band.HELD), "a held leader holds its party");
        context.complete();
    }

    @GameTest
    public void onlyReducedNpcsWakeForEnemies(TestContext context) {
        context.assertEquals(Band.FULL, NpcDetail.promote(Band.REDUCED, true), "a reduced npc with an enemy near goes full");
        context.assertEquals(Band.REDUCED, NpcDetail.promote(Band.REDUCED, false), "and stays reduced without one");
        context.assertEquals(Band.HELD, NpcDetail.promote(Band.HELD, true), "two hostile camps with no player near stay held");
        context.assertEquals(Band.FULL, NpcDetail.promote(Band.FULL, false), "full stays full");
        context.complete();
    }

    @GameTest
    public void queueCapsStartsEachTick(TestContext context) {
        PathQueue.Ledger ledger = new PathQueue.Ledger();
        int granted = 0;
        for (int i = 0; i < 12; i++)
            if (ledger.take(UUID.randomUUID(), 0, 8))
                granted++;
        context.assertEquals(8, granted, "8 starts in one tick");
        context.assertTrue(ledger.take(UUID.randomUUID(), 1, 8), "a new tick has fresh starts");
        context.complete();
    }

    @GameTest
    public void refusedNpcsGoFirst(TestContext context) {
        PathQueue.Ledger ledger = new PathQueue.Ledger();
        List<UUID> refused = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            UUID id = UUID.randomUUID();
            if (!ledger.take(id, 0, 8))
                refused.add(id);
        }
        context.assertEquals(4, refused.size(), "4 refused on the first tick");
        context.assertTrue(ledger.isWaiting(refused.getFirst()), "a refused npc is remembered");
        int newcomers = 0;
        for (int i = 0; i < 8; i++)
            if (ledger.take(UUID.randomUUID(), 1, 8))
                newcomers++;
        context.assertEquals(4, newcomers, "half the starts are kept while npcs wait");
        for (UUID id : refused)
            context.assertTrue(ledger.take(id, 1, 8), "a waiting npc gets a kept start");
        context.assertTrue(!ledger.isWaiting(refused.getFirst()), "a served npc stops waiting");
        context.complete();
    }

    @GameTest
    public void unqueuedSearchesCountButNeverWait(TestContext context) {
        PathQueue.Ledger ledger = new PathQueue.Ledger();
        for (int i = 0; i < 9; i++)
            ledger.count(0);
        context.assertEquals(9, ledger.used(0), "combat and re-routing searches go past the cap");
        context.assertTrue(!ledger.take(UUID.randomUUID(), 0, 8), "but they use up the everyday starts");
        context.complete();
    }

    @GameTest
    public void waitersAreForgotten(TestContext context) {
        PathQueue.Ledger ledger = new PathQueue.Ledger();
        for (int i = 0; i < 8; i++)
            ledger.take(UUID.randomUUID(), 0, 8);
        UUID late = UUID.randomUUID();
        context.assertTrue(!ledger.take(late, 0, 8), "refused when full");
        ledger.used(PathQueue.Ledger.WAIT_MEMORY_TICKS + 1);
        context.assertTrue(!ledger.isWaiting(late), "an npc that never came back is dropped");
        int granted = 0;
        for (int i = 0; i < 8; i++)
            if (ledger.take(UUID.randomUUID(), PathQueue.Ledger.WAIT_MEMORY_TICKS + 1, 8))
                granted++;
        context.assertEquals(8, granted, "with nobody waiting no starts are kept back");
        context.complete();
    }

    // An environment of its own runs it in a batch of its own, so no other test's players are about
    @GameTest(maxTicks = 60, environment = "middle-earth-test:npc_detail_band")
    public void npcBandFollowsDistanceUntilAttacked(TestContext context) {
        NpcEntity npc = context.spawnEntity(EntitiesME.NPC, new BlockPos(1, 2, 1));
        // A classless npc removes itself where no biome gives it one, and a monster-group mob with no player near despawns
        npc.prepareNpcIdentifier(Identifier.of("middle-earth", "longbeards.erebor.militia"));
        npc.setPersistent();
        context.runAtTick(25, () -> {
            context.assertTrue(npc.isAlive(), "the npc is still there");
            double reduced = NpcDetail.heldEdge(Performance.current(), context.getWorld().getServer());
            context.assertTrue(NpcDetail.nearestPlayerSquared(npc) > reduced * reduced,
                    "a player is within reduced range, so another test left a mock player logged in");
            context.assertEquals(Band.HELD, npc.getDetail(), "with no player in reduced range the npc is held");
            context.assertTrue(npc.getNavigation().isIdle(), "a held npc doesn't walk");
            // What a hit from a living attacker records, shields or not
            npc.setAttacker(context.spawnEntity(EntityType.ZOMBIE, new BlockPos(3, 2, 3)));
        });
        context.runAtTick(27, () -> {
            context.assertEquals(Band.FULL, npc.getDetail(), "being attacked brings full detail at once");
            context.complete();
        });
    }

    @GameTest
    public void nearNpcsKeepAQuarterOfStarts(TestContext context) {
        PathQueue.Ledger ledger = new PathQueue.Ledger();
        int far = 0;
        UUID lastFar = null;
        for (int i = 0; i < 8; i++) {
            lastFar = UUID.randomUUID();
            if (ledger.take(lastFar, 0, 8, false))
                far++;
        }
        context.assertEquals(6, far, "far npcs leave a quarter of the starts");
        context.assertTrue(ledger.take(UUID.randomUUID(), 0, 8, true), "a near npc gets a kept start");
        context.assertTrue(ledger.take(UUID.randomUUID(), 0, 8, true), "far waiters don't hold back near npcs");
        context.assertTrue(!ledger.take(UUID.randomUUID(), 0, 8, true), "the cap still holds");
        context.assertTrue(ledger.take(lastFar, 1, 8, false), "a far waiter starts on the next tick");
        context.complete();
    }

    // A wall with its ends 20 blocks either side: a 16-block hop search dead-ends, a full-length one goes round.
    // An environment of its own, so the only player is the one this test puts at reduced range
    @GameTest(maxTicks = 500, environment = "middle-earth-test:npc_detail_reduced")
    public void aReducedNpcFindsTheWayRound(TestContext context) {
        for (int x = -2; x <= 42; x++)
            for (int z = -2; z <= 8; z++) {
                context.setBlockState(new BlockPos(x, 1, z), Blocks.STONE.getDefaultState());
                for (int y = 2; y <= 4; y++)
                    context.setBlockState(new BlockPos(x, y, z), z == 4 && x >= 1 && x <= 39 ? Blocks.STONE.getDefaultState() : Blocks.AIR.getDefaultState());
            }
        // The npc stands outside the test's own area, where entities only tick in forced chunks
        ChunkPos middle = new ChunkPos(context.getAbsolutePos(new BlockPos(20, 2, 2)));
        List<ChunkPos> forced = ChunkPos.stream(middle, 1).filter(chunk -> context.getWorld().setChunkForced(chunk.x, chunk.z, true)).toList();
        NpcEntity npc = npc(context, "longbeards.erebor.militia", new BlockPos(20, 2, 2));
        ServerPlayerEntity player = context.createMockCreativeServerPlayerInWorld();
        player.refreshPositionAndAngles(context.getAbsolutePos(new BlockPos(20, 2, 2)).add(80, 0, 0), 0, 0);
        BlockPos target = context.getAbsolutePos(new BlockPos(20, 2, 6));
        whenTicked(context, npc, 2 * NpcDetail.RECHECK_TICKS, 400, () -> {
            // Out before anything can fail, or the next test finds this player still about
            MockPlayers.logOut(context, player);
            context.assertTrue(npc.age >= 2 * NpcDetail.RECHECK_TICKS, "the npc's chunk ticks (it has run " + npc.age + " ticks)");
            context.assertEquals(Band.REDUCED, npc.getDetail(), "80 blocks off the npc is at reduced detail");
            context.assertTrue(Math.abs(npc.getX() - target.getX()) < 4, "the npc stayed by the middle of the wall");
            NpcNavigation navigation = (NpcNavigation) npc.getNavigation();
            navigation.stop();
            Path hop = navigation.findPathTo(target, 0);
            context.assertTrue(hop == null || !hop.reachesTarget(), "a 16-block hop doesn't reach round the wall");
            navigation.startMovingAlong(hop, 1);
            // As the walker does: stop first, or the stalled path comes back unsearched
            navigation.stop();
            navigation.searchFullLength();
            Path whole = navigation.findPathTo(target, 0);
            context.assertTrue(whole != null && whole.reachesTarget(), "the full-length search goes round");
            npc.discard();
            forced.forEach(chunk -> context.getWorld().setChunkForced(chunk.x, chunk.z, false));
            context.complete();
        });
    }

    // Entities tick in the same order each tick, so without a bound the last far npc could lose every time. Bounded, not
    // guaranteed: overdue starts share a quarter of the cap a tick
    @GameTest
    public void aRefusedNpcIsServedWithinTheBound(TestContext context) {
        PathQueue.Ledger ledger = new PathQueue.Ledger();
        UUID starved = UUID.randomUUID();
        int startedOn = -1;
        for (int tick = 0; tick < 20 && startedOn < 0; tick++) {
            for (int i = 0; i < 4; i++)
                ledger.take(UUID.randomUUID(), tick * 20, 4, true);
            if (ledger.take(starved, tick * 20, 4, false))
                startedOn = tick;
        }
        context.assertEquals(PathQueue.Ledger.STARVE_LIMIT, startedOn, "a far npc refused 5 thinks running starts on the 6th");
        context.complete();
    }

    // Overdue starts go past the cap, but only a quarter of it a tick, so a whole town waking at once doesn't spike
    @GameTest
    public void overdueStartsAreCapped(TestContext context) {
        PathQueue.Ledger ledger = new PathQueue.Ledger();
        List<UUID> starved = List.of(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        for (int tick = 0; tick < PathQueue.Ledger.STARVE_LIMIT; tick++) {
            for (int i = 0; i < 4; i++)
                ledger.take(UUID.randomUUID(), tick * 20, 4, true);
            for (UUID id : starved)
                context.assertTrue(!ledger.take(id, tick * 20, 4, false), "refused while the near npcs fill the cap");
        }
        int now = PathQueue.Ledger.STARVE_LIMIT * 20;
        for (int i = 0; i < 4; i++)
            ledger.take(UUID.randomUUID(), now, 4, true);
        int granted = 0;
        for (UUID id : starved)
            if (ledger.take(id, now, 4, false))
                granted++;
        context.assertEquals(1, granted, "one overdue start a tick on a cap of 4");
        context.complete();
    }

    // A behaviour that starts and fails at once mustn't make its npc think every tick
    @GameTest
    public void requestedThinksAreRateLimited(TestContext context) {
        context.assertTrue(!NpcDetail.mayRequestThink(10, 9, NpcDetail.FULL_THINK_TICKS), "full detail: not two ticks running");
        context.assertTrue(NpcDetail.mayRequestThink(11, 9, NpcDetail.FULL_THINK_TICKS), "full detail: again after a think interval");
        context.assertTrue(!NpcDetail.mayRequestThink(20, 5, NpcDetail.SLOW_THINK_TICKS), "reduced: not within 20 ticks");
        context.assertTrue(NpcDetail.mayRequestThink(25, 5, NpcDetail.SLOW_THINK_TICKS), "reduced: again after 20");
        context.complete();
    }

    @GameTest(maxTicks = 40)
    public void spectatorsCountAsViewers(TestContext context) {
        NpcEntity npc = npc(context, "longbeards.erebor.militia", new BlockPos(1, 2, 1));
        ServerPlayerEntity player = context.createMockCreativeServerPlayerInWorld();
        player.changeGameMode(GameMode.SPECTATOR);
        player.refreshPositionAndAngles(context.getAbsolutePos(new BlockPos(4, 2, 1)), 0, 0);
        context.runAtTick(5, () -> {
            context.assertTrue(NpcDetail.nearestPlayerSquared(npc) <= npc.squaredDistanceTo(player), "a spectator counts as a viewer");
            context.assertTrue(!npc.canTarget(player), "a spectator is never a target");
            MockPlayers.logOut(context, player);
            npc.discard();
            context.complete();
        });
    }

    // A short range keeps the check inside this test's own area
    @GameTest(maxTicks = 40)
    public void anEnemyNearWakesAnNpc(TestContext context) {
        NpcEntity soldier = npc(context, "gondor.soldier", new BlockPos(4, 2, 4));
        NpcEntity ally = npc(context, "gondor.soldier", new BlockPos(5, 2, 4));
        NpcEntity[] orc = new NpcEntity[1];
        context.runAtTick(5, () -> {
            context.assertTrue(!NpcDetail.enemyNear(soldier, 3), "an ally doesn't wake it");
            orc[0] = npc(context, "mordor.warrior", new BlockPos(6, 2, 4));
        });
        context.runAtTick(10, () -> {
            context.assertTrue(NpcDetail.enemyNear(soldier, 3), "an orc in range wakes it");
            context.assertEquals(Band.FULL, NpcDetail.promote(Band.REDUCED, NpcDetail.enemyNear(soldier, 3)), "a reduced npc with an enemy near is full detail");
            context.assertEquals(Band.HELD, NpcDetail.promote(Band.HELD, true), "a held npc stays held, since nobody is close enough to see");
            soldier.discard();
            ally.discard();
            orc[0].discard();
            context.complete();
        });
    }

    // Runs the check once the npc has ticked this often, or when the ticks left run out. An idle test server runs its ticks
    // far faster than a forced chunk loads, so each look that finds it short gives the loading 50 ms of real time
    private static void whenTicked(TestContext context, NpcEntity npc, int age, int ticksLeft, Runnable check) {
        context.waitAndRun(5, () -> {
            if (npc.age >= age || ticksLeft <= 0) {
                check.run();
                return;
            }
            LockSupport.parkNanos(50_000_000L);
            whenTicked(context, npc, age, ticksLeft - 5, check);
        });
    }

    // Hits per tick for a one-in-n cue rolled at thinks every base to base + spread - 1 ticks
    private static double cueRate(Random random, int oneIn, int base, int spread, int ticks) {
        int hits = 0;
        int covered;
        for (int tick = 0; tick < ticks; tick += covered) {
            covered = base + (spread > 0 ? random.nextInt(spread) : 0);
            if (NpcDetail.hits(random.nextInt(oneIn * 10), covered))
                hits++;
        }
        return (double) hits / ticks;
    }

    // A classless npc removes itself where no biome gives it one, and a monster-group mob with no player near despawns
    private static NpcEntity npc(TestContext context, String id, BlockPos pos) {
        NpcEntity npc = context.spawnEntity(EntitiesME.NPC, pos);
        npc.prepareNpcIdentifier(Identifier.of("middle-earth", id));
        npc.setPersistent();
        return npc;
    }
}

package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.goal.PrioritizedGoal;
import net.minecraft.entity.passive.CowEntity;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.Vec3d;
import net.sevenstars.middleearth.perf.ActivationRange;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Idle mobs far from every player tick one tick in four; they must still behave as vanilla does, only more slowly. A
 * test world has no players, so every mob here is far. Cows are spawned on two neighbouring ticks so both parities of
 * spawn tick and of entity id are covered. Each cow must start a goal (vanilla starts goals only on every other tick
 * of a mob's age), its age must step by one only on the ticks it runs, and an "age % 20" check must come round for it.
 */
public class ActivationRangeTests {
    // long enough that a cow starting no goal is no accident: each check has about a 2% chance to start one
    private static final int PER_TICK = 4, WATCH = 6000, GATE = 20;

    @GameTest(maxTicks = WATCH + 40)
    public void farIdleMobsStillStartGoals(TestContext context) {
        context.assertTrue(ActivationRange.ENABLED, "activation range is off, so this test checks nothing");
        for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) context.setBlockState(x, 0, z, Blocks.STONE);
        List<CowEntity> cows = new ArrayList<>();
        Map<CowEntity, Integer> lastAge = new HashMap<>();
        Set<CowEntity> started = new HashSet<>(), gated = new HashSet<>(), skipped = new HashSet<>();
        spawn(context, cows, 1.5);
        context.waitAndRun(1, () -> spawn(context, cows, 5.5));
        context.runAtEveryTick(() -> {
            for (CowEntity cow : cows) {
                Integer before = lastAge.put(cow, cow.age);
                if (before == null) continue;
                int step = cow.age - before;
                context.assertTrue(step == 0 || step == 1, "cow " + cow.getId() + "'s age jumped by " + step + " in one tick");
                if (step == 0) skipped.add(cow);
                if (step == 1 && cow.age % GATE == 0) gated.add(cow);
                if (cow.goalSelector.getGoals().stream().anyMatch(PrioritizedGoal::isRunning)) started.add(cow);
            }
        });
        context.waitAndRun(WATCH, () -> {
            context.assertTrue(cows.size() == 2 * PER_TICK, "not every cow spawned");
            context.assertTrue(!skipped.isEmpty(), "no cow ever skipped a tick, so activation range never applied");
            for (CowEntity cow : cows) {
                String name = "cow " + cow.getId() + " (id mod 4 = " + Math.floorMod(cow.getId(), 4) + ")";
                context.assertTrue(started.contains(cow), name + " never started a goal in " + WATCH + " ticks");
                context.assertTrue(gated.contains(cow), name + " never ran a tick at an age that is a multiple of " + GATE);
            }
            cows.forEach(CowEntity::discard);
            context.complete();
        });
    }

    private static void spawn(TestContext context, List<CowEntity> cows, double z) {
        for (int i = 0; i < PER_TICK; i++) cows.add(context.spawnEntity(EntityType.COW, new Vec3d(1.5 + i * 1.5, 1, z)));
    }
}

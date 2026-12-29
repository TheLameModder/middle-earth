package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.test.TestContext;
import net.sevenstars.middleearth.perf.GenTraffic;
import net.sevenstars.middleearth.perf.ShutdownTaskBound;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;

/**
 * Stuck generation steps and the stop's task-loop bound, on GenTraffic instances of the test's own with a test clock.
 * A step the pool refused or lost is run once its age limit passes (at a stop, on a thread of its own); a step
 * still running past the limit is never completed early, gives its lane back but keeps its claims, and as many may be
 * released as lanes are open, no more; a chain of steps each waiting on the next, longer than the lanes, completes once
 * the waiting steps are released; and the bound ends a task loop that never reaches its own end.
 */
public class StuckStepTests {
    private static final long SECOND = 1_000_000_000L;
    private static final int KIND = 5;
    private static final int SAVE_LIMIT = 256;
    private static final long BOUND_TEST_NANOS = 50_000_000L;
    private static final long BOUND_TEST_LIMIT_NANOS = SECOND;
    private static final long STOP_RUN_WAIT_SECONDS = 5;

    private static GenTraffic traffic(Executor executor, AtomicLong clock) {
        GenTraffic traffic = new GenTraffic(executor, () -> 0, SAVE_LIMIT);
        traffic.clockForTests(clock::get);
        return traffic;
    }

    @GameTest
    public void refusedStepRunsAtTheStop(TestContext context) {
        AtomicLong clock = new AtomicLong();
        GenTraffic traffic = traffic(task -> {
            throw new RejectedExecutionException("test pool shut down");
        }, clock);
        CompletableFuture<String> result = traffic.submit(KIND, 0, 0, 0, () -> CompletableFuture.completedFuture("done"));
        context.assertTrue(!result.isDone() && traffic.running() == 1, "a refused step didn't stay queued on its lane");
        clock.addAndGet(6 * SECOND);
        traffic.sweepStuck(true);
        context.assertTrue("done".equals(await(result)), "the stop didn't run a refused step");
        context.assertTrue(traffic.running() == 0 && traffic.overdue() == 0, "a refused step left counts behind");
        context.complete();
    }

    // a stop-time run is on a thread of its own
    private static String await(CompletableFuture<String> result) {
        try {
            return result.get(STOP_RUN_WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (ExecutionException | TimeoutException e) {
            return null;
        }
    }

    @GameTest
    public void lostStepIsExecutedAgain(TestContext context) {
        AtomicLong clock = new AtomicLong();
        AtomicInteger calls = new AtomicInteger();
        GenTraffic traffic = traffic(task -> {
            if (calls.getAndIncrement() > 0) task.run();
        }, clock);
        AtomicInteger runs = new AtomicInteger();
        CompletableFuture<String> result = traffic.submit(KIND, 0, 0, 0, () -> {
            runs.incrementAndGet();
            return CompletableFuture.completedFuture("done");
        });
        clock.addAndGet(30 * SECOND);
        traffic.sweepStuck(false);
        context.assertTrue(!result.isDone(), "a lost step was run again before its age limit");
        clock.addAndGet(31 * SECOND);
        traffic.sweepStuck(false);
        context.assertTrue("done".equals(result.getNow(null)) && runs.get() == 1, "a lost step wasn't run exactly once");
        context.assertTrue(traffic.running() == 0, "a lost step left its lane counted");
        context.complete();
    }

    @GameTest
    public void slowStepKeepsItsClaimsAndItsResult(TestContext context) {
        AtomicLong clock = new AtomicLong();
        GenTraffic traffic = traffic(Runnable::run, clock);
        CompletableFuture<String> slow = new CompletableFuture<>();
        CompletableFuture<String> first = traffic.submit(KIND, 0, 0, 0, () -> slow);
        clock.addAndGet(61 * SECOND);
        traffic.sweepStuck(false);
        context.assertTrue(!first.isDone(), "a running step was completed early");
        context.assertTrue(traffic.running() == 0 && traffic.overdue() == 1, "a slow step didn't give back its lane");
        CompletableFuture<String> sameChunk = traffic.submit(KIND, 0, 0, 0, () -> CompletableFuture.completedFuture("same"));
        CompletableFuture<String> elsewhere = traffic.submit(KIND, 5, 5, 0, () -> CompletableFuture.completedFuture("elsewhere"));
        context.assertTrue(!sameChunk.isDone(), "a step started on a chunk a released step still claims");
        context.assertTrue(elsewhere.isDone(), "a released lane wasn't used");
        // the live step's own late result stands, and only then may its chunk be taken
        slow.complete("late");
        context.assertTrue("late".equals(first.getNow(null)), "a late step's own result was lost");
        context.assertTrue("same".equals(sameChunk.getNow(null)), "the claim wasn't freed when the slow step settled");
        context.assertTrue(traffic.running() == 0 && traffic.overdue() == 0, "a settled slow step left counts behind");
        context.complete();
    }

    @GameTest
    public void stuckRunningStepIsWaitedOnAndNamed(TestContext context) {
        AtomicLong clock = new AtomicLong();
        GenTraffic traffic = traffic(Runnable::run, clock);
        CompletableFuture<String> never = new CompletableFuture<>();
        CompletableFuture<String> result = traffic.submit(KIND, 7, 7, 0, () -> never);
        for (int pass = 1; pass <= 3; pass++) {
            clock.addAndGet(61 * SECOND);
            traffic.sweepStuck(true);
            context.assertTrue(!result.isDone(), "the stop completed a running step on pass " + pass);
        }
        context.assertTrue(GenTraffic.describeAll().contains("s" + KIND + " at 7,7 running"), "the diagnostics don't name the running step");
        never.complete("finally");
        context.assertTrue("finally".equals(result.getNow(null)) && traffic.overdue() == 0, "the step didn't finish once its work did");
        context.complete();
    }

    @GameTest
    public void releasedStepsAreCappedAtTheOpenLanes(TestContext context) {
        AtomicLong clock = new AtomicLong();
        GenTraffic traffic = traffic(Runnable::run, clock);
        int max = GenTraffic.maxLanes();
        List<CompletableFuture<String>> work = new ArrayList<>();
        for (int i = 0; i < 4 * max; i++) {
            CompletableFuture<String> pending = new CompletableFuture<>();
            work.add(pending);
            traffic.submit(KIND, 3 * i, 0, 0, () -> pending);
        }
        for (int round = 0; round < 3; round++) {
            clock.addAndGet(61 * SECOND);
            traffic.sweepStuck(false);
            context.assertTrue(traffic.overdue() <= max && traffic.running() + traffic.overdue() <= 2 * max,
                    "released steps passed the cap: " + traffic.overdue() + " released, " + traffic.running() + " running");
        }
        for (CompletableFuture<String> pending : work) pending.complete("done");
        context.assertTrue(traffic.running() == 0 && traffic.overdue() == 0, "counts were left after every step settled");
        context.complete();
    }

    @GameTest
    public void chainLongerThanTheLanesCompletes(TestContext context) {
        AtomicLong clock = new AtomicLong();
        GenTraffic traffic = traffic(Runnable::run, clock);
        // longer than the open lanes, within the twice-the-lanes bound that released steps may reach
        int length = traffic.lanes() + 2;
        CompletableFuture<String> head = link(traffic, 0, length);
        clock.addAndGet(61 * SECOND);
        traffic.sweepStuck(false);
        clock.addAndGet(61 * SECOND);
        traffic.sweepStuck(false);
        context.assertTrue("end".equals(head.getNow(null)), "a chain of waiting steps didn't complete");
        context.assertTrue(traffic.running() == 0 && traffic.overdue() == 0, "the chain left counts behind");
        context.complete();
    }

    // a step whose work submits the next and waits on it; the last one finishes at once
    private static CompletableFuture<String> link(GenTraffic traffic, int index, int length) {
        return traffic.submit(KIND, 4 * index, 9, 0, () -> index + 1 == length
                ? CompletableFuture.completedFuture("end") : link(traffic, index + 1, length));
    }

    @GameTest
    public void boundEndsATaskLoopThatNeverEnds(TestContext context) {
        int before = ShutdownTaskBound.returns();
        long start = System.nanoTime();
        BooleanSupplier bounded = ShutdownTaskBound.bounded(() -> false, BOUND_TEST_NANOS, () -> "test loop");
        context.getWorld().getServer().runTasks(bounded);
        long took = System.nanoTime() - start;
        context.assertTrue(took < BOUND_TEST_LIMIT_NANOS, "the bounded loop ran " + took / 1_000_000L + " ms");
        context.assertTrue(ShutdownTaskBound.returns() == before + 1, "the bounded return wasn't counted once");
        BooleanSupplier finished = ShutdownTaskBound.bounded(() -> true, BOUND_TEST_NANOS, () -> "test loop");
        context.assertTrue(finished.getAsBoolean() && ShutdownTaskBound.returns() == before + 1, "a loop at its own end was counted as bounded");
        context.complete();
    }
}

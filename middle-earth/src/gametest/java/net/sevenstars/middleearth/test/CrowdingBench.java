package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ExperienceOrbEntity;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.rule.GameRules;
import net.sevenstars.middleearth.perf.crowd.CrowdPush;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The crowding benchmark: packed cows, item piles and orb piles, each timed with the push cap off (vanilla) and on.
 * <p>
 * Every scenario lets the crowd settle for 100 ticks, then reads the server's own tick times for 600 ticks. Results are
 * appended to crowding_bench.csv in the game folder. The behaviour checks compare the cap against vanilla in the same
 * run: cramming deaths, the pushes a player in the pile receives, and how far a loose herd spreads and drifts.
 * <p>
 * These are manual tests, never part of the normal run. Run each on its own (for example
 * "/test run middle-earth-test:crowdingbench_cows200") on an otherwise idle server, so other tests don't share the
 * tick times.
 */
public class CrowdingBench {
    private static final int SETTLE = 100, MEASURE = 600, WINDOW = 100, CAP = 8;
    private static final int[] BOTH = {0, CAP}, VANILLA_ONLY = {0};
    // how far apart, in blocks, the crowd starts across the middle of its block
    private static final double JITTER = 0.6;
    private static final Vec3d PEN = new Vec3d(3.5, 1, 3.5);
    private static final Item[] UNSTACKABLE = {Items.WOODEN_SWORD, Items.STONE_SWORD, Items.IRON_SWORD, Items.WOODEN_PICKAXE,
            Items.STONE_PICKAXE, Items.IRON_PICKAXE, Items.WOODEN_AXE, Items.STONE_AXE, Items.IRON_AXE, Items.WOODEN_SHOVEL,
            Items.STONE_SHOVEL, Items.IRON_SHOVEL, Items.WOODEN_HOE, Items.STONE_HOE, Items.IRON_HOE, Items.BOW, Items.SHEARS};

    /** One timed phase: its cap, its tick times and whatever the scenario measured. */
    private record Result(int limit, double meanMs, double p99Ms, double metric) {
    }

    /** Runs one scenario's phases tick by tick, then hands the results to the scenario's checks. */
    private static final class Bench {
        final TestContext context;
        final String name;
        final int[] limits;
        final Function<Bench, List<Entity>> spawn;
        final Function<Bench, Double> measure;
        final Consumer<List<Result>> check;
        final List<Result> results = new ArrayList<>();
        final List<Long> tickNanos = new ArrayList<>();
        List<Entity> crowd = List.of();
        int phase, tick;
        double perTick;
        long playerPushesAtStart;

        Bench(TestContext context, String name, int[] limits, Function<Bench, List<Entity>> spawn, Function<Bench, Double> measure,
              Consumer<List<Result>> check) {
            this.context = context;
            this.name = name;
            this.limits = limits;
            this.spawn = spawn;
            this.measure = measure;
            this.check = check;
        }

        void start() {
            context.runAtEveryTick(this::step);
        }

        private void step() {
            if (phase >= limits.length) return;
            if (tick == 0) begin();
            tick++;
            if (tick > SETTLE && (tick - SETTLE) % WINDOW == 0) copyTickTimes();
            if (tick == SETTLE + MEASURE) finish();
        }

        private void begin() {
            CrowdPush.setLimit(limits[phase]);
            tickNanos.clear();
            perTick = 0;
            playerPushesAtStart = CrowdPush.playerPushes();
            crowd = spawn.apply(this);
        }

        private void copyTickTimes() {
            for (long t : context.getWorld().getServer().getTickTimes()) tickNanos.add(t);
        }

        private void finish() {
            double metric = measure.apply(this);
            long[] sorted = tickNanos.stream().mapToLong(Long::longValue).sorted().toArray();
            double mean = Arrays.stream(sorted).average().orElse(0) / 1e6;
            double p99 = sorted.length == 0 ? 0 : sorted[Math.min(sorted.length - 1, sorted.length * 99 / 100)] / 1e6;
            results.add(new Result(limits[phase], mean, p99, metric));
            for (Entity e : crowd) e.discard();
            phase++;
            tick = 0;
            if (phase == limits.length) end();
        }

        private void end() {
            CrowdPush.setLimit(CAP);
            write(name, results);
            check.accept(results);
            context.complete();
        }
    }

    // ---- scenarios -------------------------------------------------------------------------------------------------

    @GameTest(maxTicks = 2 * (SETTLE + MEASURE) + 40, manualOnly = true, required = false)
    public void cows50(TestContext context) {
        packedCows(context, 50);
    }

    @GameTest(maxTicks = 2 * (SETTLE + MEASURE) + 40, manualOnly = true, required = false)
    public void cows100(TestContext context) {
        packedCows(context, 100);
    }

    @GameTest(maxTicks = 2 * (SETTLE + MEASURE) + 40, manualOnly = true, required = false)
    public void cows200(TestContext context) {
        packedCows(context, 200);
    }

    @GameTest(maxTicks = 2 * (SETTLE + MEASURE) + 40, manualOnly = true, required = false)
    public void cows400(TestContext context) {
        packedCows(context, 400);
    }

    /** Timing only: cramming damage off so the pile keeps its size, as in most mob farms. */
    private void packedCows(TestContext context, int count) {
        pen(context);
        Rules rules = Rules.set(context, 0);
        new Bench(context, "cows " + count, BOTH, b -> cows(b.context, count, PEN), b -> 0.0, results -> rules.restore()).start();
    }

    /** Cramming damage with the gamerule at its default: the cap must kill as many as vanilla. */
    @GameTest(maxTicks = 2 * (SETTLE + MEASURE) + 40, manualOnly = true, required = false)
    public void crammingDeaths(TestContext context) {
        pen(context);
        Rules rules = Rules.set(context, 24);
        List<Result> inPen = new ArrayList<>(), outside = new ArrayList<>(), highest = new ArrayList<>();
        new Bench(context, "cramming deaths (60 cows, gamerule 24)", BOTH, b -> cows(b.context, 60, PEN), b -> {
            penPositions(b, inPen, outside, highest);
            return (double) b.crowd.stream().filter(e -> !e.isAlive()).count();
        }, results -> {
            rules.restore();
            write("cramming pen: live cows inside the pen", inPen);
            write("cramming pen: live cows outside the pen", outside);
            write("cramming pen: highest cow above the floor", highest);
            double vanilla = results.get(0).metric(), capped = results.get(1).metric();
            context.assertTrue(Math.abs(vanilla - capped) <= 2, "cramming deaths differ: vanilla " + vanilla + ", capped " + capped);
        }).start();
    }

    /** A player standing in a packed pen gets every push vanilla gives. */
    @GameTest(maxTicks = 2 * (SETTLE + MEASURE) + 40, manualOnly = true, required = false)
    public void playerInThePile(TestContext context) {
        pen(context);
        Rules rules = Rules.set(context, 0);
        var player = context.createMockCreativeServerPlayerInWorld();
        player.refreshPositionAndAngles(context.getAbsolutePos(BlockPos.ofFloored(PEN)), 0, 0);
        new Bench(context, "player in a pile of 100", BOTH, b -> cows(b.context, 100, PEN),
                b -> (CrowdPush.playerPushes() - b.playerPushesAtStart) / (double) (SETTLE + MEASURE), results -> {
            rules.restore();
            MockPlayers.logOut(context, player);
            double vanilla = results.get(0).metric(), capped = results.get(1).metric();
            context.assertTrue(vanilla > 0, "the player was never pushed");
            context.assertTrue(Math.abs(vanilla - capped) <= vanilla * 0.02, "pushes onto the player: vanilla " + vanilla + "/tick, capped " + capped);
        }).start();
    }

    /** A loose herd in the open: the cap must spread it as far as vanilla and not push it one way. */
    @GameTest(maxTicks = 6 * (SETTLE + MEASURE) + 40, manualOnly = true, required = false)
    public void herdSpreadAndDrift(TestContext context) {
        Rules rules = Rules.set(context, 0);
        Vec3d centre = new Vec3d(3.5, 1, 3.5);
        int[] limits = {0, CAP, 0, CAP, 0, CAP};
        List<Vec3d> shifts = new ArrayList<>();
        new Bench(context, "herd of 100 in the open", limits, b -> cows(b.context, 100, centre), b -> {
            Vec3d start = context.getAbsolute(centre);
            Vec3d mean = b.crowd.stream().map(Entity::getEntityPos).reduce(Vec3d.ZERO, Vec3d::add).multiply(1.0 / b.crowd.size());
            shifts.add(mean.subtract(start).multiply(1, 0, 1));
            return b.crowd.stream().mapToDouble(e -> e.getEntityPos().subtract(start).horizontalLength()).average().orElse(0);
        }, results -> {
            rules.restore();
            double spreadVanilla = 0, spreadCapped = 0, driftVanilla = 0, driftCapped = 0;
            for (int i = 0; i < results.size(); i++) {
                boolean capped = results.get(i).limit() > 0;
                if (capped) spreadCapped += results.get(i).metric(); else spreadVanilla += results.get(i).metric();
                if (capped) driftCapped += shifts.get(i).horizontalLength(); else driftVanilla += shifts.get(i).horizontalLength();
            }
            context.assertTrue(spreadVanilla > 0.1, "the herd never spread, so this test checks nothing");
            context.assertTrue(Math.abs(spreadCapped - spreadVanilla) <= spreadVanilla * 0.10,
                    "the herd spread " + spreadCapped / 3 + " blocks with the cap, " + spreadVanilla / 3 + " without");
            context.assertTrue(driftCapped <= driftVanilla + 3.0, "the herd drifted " + driftCapped / 3 + " blocks with the cap, " + driftVanilla / 3 + " without");
        }).start();
    }

    /** 500 tools that can never merge, falling on a hopper into a chest. */
    @GameTest(maxTicks = SETTLE + MEASURE + 40, manualOnly = true, required = false)
    public void unmergeableItemsOnAHopper(TestContext context) {
        hopper(context);
        new Bench(context, "500 unmergeable items on a hopper", VANILLA_ONLY, b -> {
            List<Entity> items = new ArrayList<>();
            for (int i = 0; i < 500; i++) items.add(context.spawnItem(UNSTACKABLE[i % UNSTACKABLE.length], new Vec3d(3.5, 4, 3.5)));
            return items;
        }, b -> 0.0, results -> { }).start();
    }

    /** The same 500 tools in the same chimney on a plain floor, to tell the items' own cost from the hopper's. */
    @GameTest(maxTicks = SETTLE + MEASURE + 40, manualOnly = true, required = false)
    public void unmergeableItemsOnTheFloor(TestContext context) {
        hopper(context);
        context.setBlockState(3, 1, 3, Blocks.STONE);
        context.setBlockState(3, 2, 3, Blocks.STONE);
        new Bench(context, "500 unmergeable items on the floor", VANILLA_ONLY, b -> {
            List<Entity> items = new ArrayList<>();
            for (int i = 0; i < 500; i++) items.add(context.spawnItem(UNSTACKABLE[i % UNSTACKABLE.length], new Vec3d(3.5, 4, 3.5)));
            return items;
        }, b -> 0.0, results -> { }).start();
    }

    /** 500 single cobblestones falling on a hopper: they merge as they land. */
    @GameTest(maxTicks = SETTLE + MEASURE + 40, manualOnly = true, required = false)
    public void mergeableItemsOnAHopper(TestContext context) {
        hopper(context);
        new Bench(context, "500 mergeable items on a hopper", VANILLA_ONLY, b -> {
            List<Entity> items = new ArrayList<>();
            for (int i = 0; i < 500; i++) items.add(context.spawnItem(Items.COBBLESTONE, new Vec3d(3.5, 4, 3.5)));
            return items;
        }, b -> 0.0, results -> { }).start();
    }

    /** 500 experience orbs dropped in one block. */
    @GameTest(maxTicks = SETTLE + MEASURE + 40, manualOnly = true, required = false)
    public void orbPile(TestContext context) {
        pen(context);
        new Bench(context, "500 experience orbs", VANILLA_ONLY, b -> {
            List<Entity> orbs = new ArrayList<>();
            ServerWorld world = context.getWorld();
            Vec3d at = context.getAbsolute(PEN);
            for (int i = 0; i < 500; i++) {
                ExperienceOrbEntity orb = new ExperienceOrbEntity(world, at.x, at.y, at.z, 1);
                world.spawnEntity(orb);
                orbs.add(orb);
            }
            return orbs;
        }, b -> 0.0, results -> { }).start();
    }

    // where a pen's crowd ended up: live cows inside the one-block pen, live cows outside it, and the highest cow's feet
    // above the floor
    private static void penPositions(Bench b, List<Result> inPen, List<Result> outside, List<Result> highest) {
        Vec3d centre = b.context.getAbsolute(PEN);
        int in = 0, out = 0;
        double top = 0;
        for (Entity e : b.crowd) {
            if (!e.isAlive()) continue;
            Vec3d at = e.getEntityPos();
            if (Math.abs(at.x - centre.x) < 0.5 && Math.abs(at.z - centre.z) < 0.5) in++; else out++;
            top = Math.max(top, at.y - centre.y);
        }
        int limit = b.limits[b.phase];
        inPen.add(new Result(limit, 0, 0, in));
        outside.add(new Result(limit, 0, 0, out));
        highest.add(new Result(limit, 0, 0, top));
    }

    // ---- setup -----------------------------------------------------------------------------------------------------

    // spread over the middle of the block from a fixed seed: mobs at exactly the same spot never push each other, and the
    // same seed puts each phase's crowd in the same place
    private static List<Entity> cows(TestContext context, int count, Vec3d at) {
        List<Entity> cows = new ArrayList<>();
        Random random = new Random(count);
        for (int i = 0; i < count; i++) {
            Vec3d spot = at.add((random.nextDouble() - 0.5) * JITTER, 0, (random.nextDouble() - 0.5) * JITTER);
            cows.add(context.spawnEntity(EntityType.COW, spot));
        }
        return cows;
    }

    // a one-block pen: a stone floor and a two-high stone ring around (3, 1, 3)
    private static void pen(TestContext context) {
        floor(context);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                context.setBlockState(3 + dx, 1, 3 + dz, Blocks.STONE);
                context.setBlockState(3 + dx, 2, 3 + dz, Blocks.STONE);
            }
        }
    }

    // a hopper on a chest, with a glass chimney above it so the items stay on the hopper
    private static void hopper(TestContext context) {
        floor(context);
        context.setBlockState(3, 1, 3, Blocks.CHEST);
        context.setBlockState(3, 2, 3, Blocks.HOPPER);
        for (int y = 3; y <= 6; y++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx != 0 || dz != 0) context.setBlockState(3 + dx, y, 3 + dz, Blocks.GLASS);
                }
            }
        }
    }

    private static void floor(TestContext context) {
        for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) context.setBlockState(x, 0, z, Blocks.STONE);
    }

    /** The gamerules a scenario changes, put back when it ends. */
    private record Rules(TestContext context, int cramming, boolean mobLoot) {
        static Rules set(TestContext context, int cramming) {
            MinecraftServer server = context.getWorld().getServer();
            GameRules rules = context.getWorld().getGameRules();
            Rules old = new Rules(context, rules.getValue(GameRules.MAX_ENTITY_CRAMMING), rules.getValue(GameRules.DO_MOB_LOOT));
            rules.setValue(GameRules.MAX_ENTITY_CRAMMING, cramming, server);
            rules.setValue(GameRules.DO_MOB_LOOT, false, server);
            return old;
        }

        void restore() {
            MinecraftServer server = context.getWorld().getServer();
            GameRules rules = context.getWorld().getGameRules();
            rules.setValue(GameRules.MAX_ENTITY_CRAMMING, cramming, server);
            rules.setValue(GameRules.DO_MOB_LOOT, mobLoot, server);
        }
    }

    private static void write(String scenario, List<Result> results) {
        Path file = FabricLoader.getInstance().getGameDir().resolve("crowding_bench.csv");
        StringBuilder rows = new StringBuilder();
        try {
            if (!Files.exists(file)) rows.append("scenario,crowdLimit,meanMs,p99Ms,metric\n");
            for (Result r : results) {
                rows.append(String.format(Locale.ROOT, "%s,%d,%.3f,%.3f,%.3f%n", scenario, r.limit(), r.meanMs(), r.p99Ms(), r.metric()));
            }
            Files.writeString(file, rows, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new IllegalStateException("could not write " + file, e);
        }
    }
}

package net.sevenstars.middleearth.test;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.random.CheckedRandom;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.math.random.RandomSplitter;
import net.minecraft.world.gen.feature.FeaturePlacementContext;
import net.minecraft.world.gen.feature.PlacedFeature;
import net.minecraft.world.gen.placementmodifier.AbstractCountPlacementModifier;
import net.minecraft.world.gen.placementmodifier.PlacementModifier;
import net.minecraft.world.gen.placementmodifier.PlacementModifierType;
import net.minecraft.world.gen.placementmodifier.SquarePlacementModifier;
import net.sevenstars.middleearth.perf.PlacementWalk;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * The stream-free placement walk must make the same random draws, in the same order, and reach the feature at the
 * same positions as vanilla's flatMap chain. 200 placed features from the registry run both ways with a recording
 * random; the feature itself is a stand-in that logs its position and draws from the same random, so a draw out of
 * place anywhere in the chain shows.
 */
public class PlacementWalkTests {
    private static final int FEATURES = 200;
    private static final long SEED = 20261228L;

    @GameTest(maxTicks = 400)
    public void placementWalkDrawsAsVanilla(TestContext context) {
        ServerWorld world = context.getWorld();
        Registry<PlacedFeature> registry = world.getRegistryManager().getOrThrow(RegistryKeys.PLACED_FEATURE);
        List<Identifier> ids = registry.getIds().stream().sorted(Comparator.comparing(Identifier::toString)).toList();
        java.util.Random pick = new java.util.Random(SEED);
        BlockPos origin = new ChunkPos(context.getAbsolutePos(BlockPos.ORIGIN)).getStartPos().withY(world.getBottomY());
        long draws = 0;
        int chained = 0;
        for (int n = 0; n < FEATURES; n++) {
            Identifier id = ids.get(pick.nextInt(ids.size()));
            PlacedFeature placed = registry.get(id);
            FeaturePlacementContext placement = new FeaturePlacementContext(world, world.getChunkManager().getChunkGenerator(), Optional.of(placed));
            LongArrayList vanilla = new LongArrayList();
            LongArrayList walked = new LongArrayList();
            vanillaChain(placed, placement, new RecordingRandom(SEED + n, vanilla), origin);
            RecordingRandom random = new RecordingRandom(SEED + n, walked);
            PlacementWalk.generate(placed, placement, random, origin, (c, r, pos, feature) -> stand(r, pos, walked));
            context.assertTrue(vanilla.equals(walked), id + ": the walk's draws or positions differ from vanilla's");
            draws += walked.size();
            if (placed.placementModifiers().size() > 1) chained++;
        }
        context.assertTrue(chained > FEATURES / 4, "too few features with chained modifiers: " + chained);
        context.assertTrue(draws > FEATURES, "too few draws to compare: " + draws);
        context.complete();
    }

    // a mod's count modifier with its own getPositions must run its own stream, not the walk's count loop
    @GameTest
    public void overriddenModifierTakesItsOwnStream(TestContext context) {
        ServerWorld world = context.getWorld();
        Registry<PlacedFeature> registry = world.getRegistryManager().getOrThrow(RegistryKeys.PLACED_FEATURE);
        PlacedFeature any = registry.stream().findFirst().orElseThrow();
        int[] streamed = new int[1];
        PlacementModifier custom = new AbstractCountPlacementModifier() {
            @Override
            protected int getCount(Random random, BlockPos pos) {
                return 3;
            }

            @Override
            public Stream<BlockPos> getPositions(FeaturePlacementContext c, Random random, BlockPos pos) {
                streamed[0]++;
                return Stream.of(pos.up(random.nextInt(5)), pos.east(random.nextInt(5)));
            }

            @Override
            public PlacementModifierType<?> getType() {
                return PlacementModifierType.COUNT;
            }
        };
        PlacedFeature placed = new PlacedFeature(any.feature(), List.of(custom, SquarePlacementModifier.of()));
        BlockPos origin = new ChunkPos(context.getAbsolutePos(BlockPos.ORIGIN)).getStartPos().withY(world.getBottomY());
        FeaturePlacementContext placement = new FeaturePlacementContext(world, world.getChunkManager().getChunkGenerator(), Optional.of(placed));
        LongArrayList vanilla = new LongArrayList();
        LongArrayList walked = new LongArrayList();
        vanillaChain(placed, placement, new RecordingRandom(SEED, vanilla), origin);
        streamed[0] = 0;
        RecordingRandom random = new RecordingRandom(SEED, walked);
        PlacementWalk.generate(placed, placement, random, origin, (c, r, pos, feature) -> stand(r, pos, walked));
        context.assertTrue(streamed[0] == 1, "the overriding modifier's own stream did not run");
        context.assertTrue(vanilla.equals(walked), "an overriding modifier walks differently from vanilla");
        context.assertTrue(walked.size() > 4, "the overriding modifier's two positions did not reach the feature");
        context.complete();
    }

    // vanilla's PlacedFeature.generate, with the stand-in at its end
    private static void vanillaChain(PlacedFeature placed, FeaturePlacementContext context, RecordingRandom random, BlockPos origin) {
        Stream<BlockPos> stream = Stream.of(origin);
        for (PlacementModifier modifier : placed.placementModifiers()) {
            stream = stream.flatMap(pos -> modifier.getPositions(context, random, pos));
        }
        stream.forEach(pos -> stand(random, pos, random.log));
    }

    // the feature stand-in: logs where it is placed and draws once, as a feature would
    private static boolean stand(Random random, BlockPos pos, LongArrayList log) {
        log.add(Long.MIN_VALUE ^ pos.asLong());
        return random.nextInt(4) == 0;
    }

    // logs every draw and its result
    private static final class RecordingRandom implements Random {
        private final Random random;
        final LongArrayList log;

        RecordingRandom(long seed, LongArrayList log) {
            this.random = new CheckedRandom(seed);
            this.log = log;
        }

        private <T extends Number> T note(int kind, T value) {
            log.add(kind);
            log.add(value.longValue() ^ Double.doubleToRawLongBits(value.doubleValue()));
            return value;
        }

        @Override
        public Random split() {
            log.add(-1);
            return random.split();
        }

        @Override
        public RandomSplitter nextSplitter() {
            log.add(-2);
            return random.nextSplitter();
        }

        @Override
        public void setSeed(long seed) {
            log.add(-3);
            random.setSeed(seed);
        }

        @Override
        public int nextInt() {
            return note(1, random.nextInt());
        }

        @Override
        public int nextInt(int bound) {
            log.add(bound);
            return note(2, random.nextInt(bound));
        }

        @Override
        public long nextLong() {
            return note(3, random.nextLong());
        }

        @Override
        public boolean nextBoolean() {
            boolean b = random.nextBoolean();
            note(4, b ? 1 : 0);
            return b;
        }

        @Override
        public float nextFloat() {
            return note(5, random.nextFloat());
        }

        @Override
        public double nextDouble() {
            return note(6, random.nextDouble());
        }

        @Override
        public double nextGaussian() {
            return note(7, random.nextGaussian());
        }
    }
}

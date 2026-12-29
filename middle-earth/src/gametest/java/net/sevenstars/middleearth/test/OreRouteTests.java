package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.structure.rule.AlwaysTrueRuleTest;
import net.minecraft.structure.rule.BlockMatchRuleTest;
import net.minecraft.structure.rule.BlockStateMatchRuleTest;
import net.minecraft.structure.rule.RandomBlockMatchRuleTest;
import net.minecraft.structure.rule.TagMatchRuleTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.random.CheckedRandom;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.math.random.Xoroshiro128PlusPlusRandom;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.OreFeatureConfig;
import net.minecraft.world.gen.feature.util.FeatureContext;
import net.sevenstars.middleearth.features.generation.gen.FeatureRegistryME;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Vanilla ore features are routed through FastOreFeature everywhere, so it must place exactly what OreFeature places
 * and leave the random where OreFeature leaves it. About 300 random configs (sizes 1-64, discard chances 0, 0.5 and 1,
 * tag, block, state, random-block and always-true targets, deepslate included) run both ways at the same origin and
 * seed over the same prepared block volume; every block and the next long of both randoms must agree.
 */
public class OreRouteTests {
    private static final int CONFIGS = 300;
    private static final int HALF = 24; // 48 blocks a side: wider than a size-64 vein reaches, so nothing lands outside
    private static final int SIDE = HALF * 2;
    private static final float[] DISCARD = {0f, 0.5f, 1f};
    private static final BlockState[] GROUND = {Blocks.STONE.getDefaultState(), Blocks.DEEPSLATE.getDefaultState(), Blocks.GRANITE.getDefaultState(),
            Blocks.DIRT.getDefaultState(), Blocks.TUFF.getDefaultState(), Blocks.AIR.getDefaultState(), Blocks.WATER.getDefaultState(), Blocks.ANDESITE.getDefaultState()};

    @GameTest(maxTicks = 400)
    public void fastOreMatchesVanillaOre(TestContext context) {
        ServerWorld world = context.getWorld();
        java.util.Random pick = new java.util.Random(20261228L);
        BlockPos origin = new ChunkPos(context.getAbsolutePos(BlockPos.ORIGIN)).getCenterAtY(world.getBottomY() + 64);
        BlockState[] ground = new BlockState[SIDE * SIDE * SIDE];
        int placedAny = 0;
        for (int n = 0; n < CONFIGS; n++) {
            for (int i = 0; i < ground.length; i++) ground[i] = GROUND[pick.nextInt(pick.nextInt(GROUND.length) + 1)];
            OreFeatureConfig config = new OreFeatureConfig(targets(pick), 1 + pick.nextInt(64), DISCARD[n % DISCARD.length]);
            long seed = pick.nextLong();
            boolean xoroshiro = n % 2 == 0;

            fill(world, origin, ground);
            Random vanillaRandom = random(seed, xoroshiro);
            boolean vanillaPlaced = Feature.ORE.generate(new FeatureContext<>(Optional.empty(), world, world.getChunkManager().getChunkGenerator(), vanillaRandom, origin, config));
            BlockState[] vanilla = read(world, origin);

            fill(world, origin, ground);
            Random fastRandom = random(seed, xoroshiro);
            boolean fastPlaced = FeatureRegistryME.FAST_ORE.generate(new FeatureContext<>(Optional.empty(), world, world.getChunkManager().getChunkGenerator(), fastRandom, origin, config));
            BlockState[] fast = read(world, origin);

            String what = "config " + n + " (size " + config.size + ", discard " + config.discardOnAirChance + ", " + config.targets.size() + " targets)";
            context.assertTrue(vanillaPlaced == fastPlaced, what + ": placed differs");
            for (int i = 0; i < vanilla.length; i++) context.assertTrue(vanilla[i] == fast[i], what + ": block " + i + " differs");
            context.assertTrue(vanillaRandom.nextLong() == fastRandom.nextLong(), what + ": the random ends in a different state");
            if (vanillaPlaced) placedAny++;
        }
        fill(world, origin, null);
        context.assertTrue(placedAny > CONFIGS / 4, "too few configs placed any ore: " + placedAny);
        context.complete();
    }

    private static List<OreFeatureConfig.Target> targets(java.util.Random pick) {
        List<OreFeatureConfig.Target> all = List.of(
                OreFeatureConfig.createTarget(new TagMatchRuleTest(BlockTags.STONE_ORE_REPLACEABLES), Blocks.COAL_ORE.getDefaultState()),
                OreFeatureConfig.createTarget(new TagMatchRuleTest(BlockTags.DEEPSLATE_ORE_REPLACEABLES), Blocks.DEEPSLATE_IRON_ORE.getDefaultState()),
                OreFeatureConfig.createTarget(new BlockMatchRuleTest(Blocks.DIRT), Blocks.GRAVEL.getDefaultState()),
                OreFeatureConfig.createTarget(new RandomBlockMatchRuleTest(Blocks.GRANITE, 0.5f), Blocks.DIORITE.getDefaultState()),
                OreFeatureConfig.createTarget(new BlockStateMatchRuleTest(Blocks.TUFF.getDefaultState()), Blocks.CALCITE.getDefaultState()),
                OreFeatureConfig.createTarget(AlwaysTrueRuleTest.INSTANCE, Blocks.EMERALD_ORE.getDefaultState()));
        List<OreFeatureConfig.Target> chosen = new ArrayList<>();
        int count = 1 + pick.nextInt(4);
        for (int i = 0; i < count; i++) chosen.add(all.get(pick.nextInt(all.size())));
        return chosen;
    }

    private static Random random(long seed, boolean xoroshiro) {
        return xoroshiro ? new Xoroshiro128PlusPlusRandom(seed) : new CheckedRandom(seed);
    }

    // straight into the sections, as both features write: no updates, no light
    private static void fill(ServerWorld world, BlockPos origin, BlockState[] ground) {
        BlockPos.Mutable pos = new BlockPos.Mutable();
        int i = 0;
        for (int y = -HALF; y < HALF; y++)
            for (int z = -HALF; z < HALF; z++)
                for (int x = -HALF; x < HALF; x++, i++) {
                    pos.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
                    section(world, pos).setBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15,
                            ground == null ? Blocks.AIR.getDefaultState() : ground[i], false);
                }
    }

    private static BlockState[] read(ServerWorld world, BlockPos origin) {
        BlockState[] out = new BlockState[SIDE * SIDE * SIDE];
        BlockPos.Mutable pos = new BlockPos.Mutable();
        int i = 0;
        for (int y = -HALF; y < HALF; y++)
            for (int z = -HALF; z < HALF; z++)
                for (int x = -HALF; x < HALF; x++, i++) {
                    pos.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
                    out[i] = section(world, pos).getBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
                }
        return out;
    }

    private static ChunkSection section(ServerWorld world, BlockPos pos) {
        return world.getChunk(pos).getSection(world.getSectionIndex(pos.getY()));
    }
}

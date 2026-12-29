package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.item.Item;
import net.minecraft.recipe.RecipeEntry;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.block.registration.NatureBlockRegistryME;
import net.sevenstars.middleearth.block.special.plants.OpenGroundMushroomBlock;

import java.util.ArrayList;
import java.util.List;

/**
 * The white mushroom grows out in the open: on grass in any light, on bare stone only in the dark, and its spreading
 * stops at a few per patch even after a long run on open grass. The field mushroom's old dishes now take it.
 */
public class WhiteMushroomTests {
    private static final int LIGHT_SETTLE_TICKS = 20;
    private static final int LONG_RUN_TICKS = 10_000;
    // the test's own 8x8 floor, so the run stays inside its structure
    private static final int PAD = 8;
    private static final long SPREAD_SEED = 42L;

    @GameTest(maxTicks = 100)
    public void growsOnGrassInAnyLightAndOnStoneOnlyInTheDark(TestContext context) {
        BlockState white = NatureBlockRegistryME.WHITE_MUSHROOM.getDefaultState();
        BlockState whiteTiller = NatureBlockRegistryME.WHITE_MUSHROOM_TILLER.getDefaultState();
        BlockState morselTiller = NatureBlockRegistryME.MORSEL_TILLER.getDefaultState();
        // grass under a glowstone-lit block, bare stone under another, and a sealed stone cell
        context.setBlockState(1, 1, 1, Blocks.GRASS_BLOCK);
        context.setBlockState(1, 3, 1, Blocks.GLOWSTONE);
        context.setBlockState(3, 1, 1, Blocks.STONE);
        context.setBlockState(3, 3, 1, Blocks.GLOWSTONE);
        for (BlockPos p : BlockPos.iterate(5, 1, 0, 7, 3, 2)) {
            if (!p.equals(new BlockPos(6, 2, 1))) context.setBlockState(p, Blocks.STONE);
        }
        context.waitAndRun(LIGHT_SETTLE_TICKS, () -> {
            ServerWorld world = context.getWorld();
            BlockPos litGrass = context.getAbsolutePos(new BlockPos(1, 2, 1));
            BlockPos litStone = context.getAbsolutePos(new BlockPos(3, 2, 1));
            BlockPos darkStone = context.getAbsolutePos(new BlockPos(6, 2, 1));
            context.assertTrue(world.getBaseLightLevel(litStone, 0) >= OpenGroundMushroomBlock.DARK_LIGHT, "the stone test spot is lit");
            context.assertTrue(world.getBaseLightLevel(darkStone, 0) < OpenGroundMushroomBlock.DARK_LIGHT, "the sealed cell is dark");
            context.assertTrue(white.canPlaceAt(world, litGrass), "a white mushroom grows on lit grass");
            context.assertFalse(white.canPlaceAt(world, litStone), "a white mushroom can't take lit bare stone");
            context.assertTrue(white.canPlaceAt(world, darkStone), "a white mushroom grows on stone in the dark");
            context.assertTrue(whiteTiller.canPlaceAt(world, litGrass), "the white tiller grows on lit grass too");
            context.assertFalse(morselTiller.canPlaceAt(world, litStone), "other tillers keep to the dark");
            context.complete();
        });
    }

    @GameTest(maxTicks = 20)
    public void spreadingStopsAtThePatchCapOnOpenGrass(TestContext context) {
        for (int x = 0; x < PAD; x++) {
            for (int z = 0; z < PAD; z++) context.setBlockState(x, 1, z, Blocks.GRASS_BLOCK);
        }
        Block white = NatureBlockRegistryME.WHITE_MUSHROOM;
        BlockPos start = context.getAbsolutePos(new BlockPos(PAD / 2, 2, PAD / 2));
        ServerWorld world = context.getWorld();
        world.setBlockState(start, white.getDefaultState());
        Random random = Random.create(SPREAD_SEED);
        for (int i = 0; i < LONG_RUN_TICKS; i++) {
            List<BlockPos> patch = mushrooms(context, white);
            BlockPos pick = patch.get(random.nextInt(patch.size()));
            world.getBlockState(pick).randomTick(world, pick, random);
        }
        List<BlockPos> patch = mushrooms(context, white);
        for (BlockPos p : patch) {
            int near = 0;
            for (BlockPos q : patch) {
                if (Math.abs(q.getX() - p.getX()) <= OpenGroundMushroomBlock.PATCH_RADIUS && Math.abs(q.getY() - p.getY()) <= 1
                        && Math.abs(q.getZ() - p.getZ()) <= OpenGroundMushroomBlock.PATCH_RADIUS) near++;
            }
            context.assertTrue(near <= OpenGroundMushroomBlock.PATCH_CAP, near + " white mushrooms crowd around " + p);
        }
        context.assertTrue(patch.size() > 1, "the white mushroom spreads at all on open grass");
        context.assertTrue(patch.size() <= OpenGroundMushroomBlock.PATCH_CAP,
                "one patch on open grass stops at the cap rather than creeping, grew to " + patch.size());
        context.complete();
    }

    @GameTest
    public void fieldMushroomDishesTakeTheWhiteMushroom(TestContext context) {
        Item white = NatureBlockRegistryME.WHITE_MUSHROOM.asItem();
        var recipes = context.getWorld().getRecipeManager();
        for (String id : new String[]{"farmer_maggots_mushroom_pie", "mushrooms_and_bacon_from_crockpot", "second_breakfast"}) {
            RecipeEntry<?> entry = recipes.values().stream()
                    .filter(r -> r.id().getValue().equals(MiddleEarth.id(id))).findFirst().orElse(null);
            context.assertTrue(entry != null, id + " loads");
        }
        context.assertTrue(Registries.ITEM.get(MiddleEarth.id("field_mushroom")) == white, "old field mushrooms come back as white mushrooms");
        context.complete();
    }

    private static List<BlockPos> mushrooms(TestContext context, Block block) {
        List<BlockPos> found = new ArrayList<>();
        for (BlockPos rel : BlockPos.iterate(0, 2, 0, PAD - 1, 3, PAD - 1)) {
            BlockPos abs = context.getAbsolutePos(rel);
            if (context.getWorld().getBlockState(abs).isOf(block)) found.add(abs.toImmutable());
        }
        return found;
    }
}

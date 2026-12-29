package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.RedstoneOreBlock;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;

import java.lang.reflect.Field;

/**
 * Random ticks land on the same blocks whichever mods share the server. A section of lit redstone ore (each random tick
 * puts one out, with no randomness of its own) is ticked from a fixed seed, and the ores put out are counted and
 * fingerprinted. Runs with and without other tick-changing mods must log the same line, and the count must sit where
 * three picks a tick over 4,096 blocks put it.
 */
public class RandomTickCountTests {
    private static final int TICKS = 200, SPEED = 3, SIDE = 16;
    private static final long SEED = 20261225L;

    @GameTest(maxTicks = 40)
    public void randomTicksLandOnTheSameBlocks(TestContext context) throws ReflectiveOperationException {
        ServerWorld world = context.getWorld();
        WorldChunk chunk = world.getChunk(1900, 1900);
        int sectionY = world.getTopSectionCoord() - 1;
        int baseX = chunk.getPos().getStartX(), baseY = ChunkSectionPos.getBlockCoord(sectionY), baseZ = chunk.getPos().getStartZ();
        BlockState lit = Blocks.REDSTONE_ORE.getDefaultState().with(RedstoneOreBlock.LIT, true);
        BlockPos.Mutable pos = new BlockPos.Mutable();
        try {
            fill(world, pos, baseX, baseY, baseZ, lit);
            // the spot stream lives in the world, not its random, so both start from the same place
            Field lcg = World.class.getDeclaredField("lcgBlockSeed");
            lcg.setAccessible(true);
            lcg.setInt(world, (int) SEED);
            for (int t = 0; t < TICKS; t++) {
                world.random.setSeed(SEED + t);
                world.tickChunk(chunk, SPEED);
            }
            int ticked = 0;
            long print = 1125899906842597L;
            for (int i = 0; i < SIDE * SIDE * SIDE; i++) {
                if (!world.getBlockState(pos.set(baseX + (i & 15), baseY + (i >> 8), baseZ + ((i >> 4) & 15))).get(RedstoneOreBlock.LIT)) {
                    ticked++;
                    print = 31 * print + i;
                }
            }
            context.getWorld().getServer().sendMessage(net.minecraft.text.Text.literal(
                    "random ticks: " + ticked + " of 4096 ores put out, pattern " + Long.toHexString(print)));
            // 600 picks over 4,096 blocks put out about 559 distinct ores; anything far off means ticks went missing
            context.assertTrue(ticked > 450 && ticked < 670, "random ticks put out " + ticked + " ores, expected about 559");
        } finally {
            fill(world, pos, baseX, baseY, baseZ, Blocks.AIR.getDefaultState());
        }
        context.complete();
    }

    private static void fill(ServerWorld world, BlockPos.Mutable pos, int x, int y, int z, BlockState state) {
        for (int i = 0; i < SIDE * SIDE * SIDE; i++)
            world.setBlockState(pos.set(x + (i & 15), y + (i >> 8), z + ((i >> 4) & 15)), state, Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
    }
}

package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.PistonBlock;
import net.minecraft.entity.FallingBlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.AutomaticItemPlacementContext;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.minecraft.world.chunk.WorldChunk;
import net.sevenstars.middleearth.features.world.placed.PlacedBlocks;
import net.sevenstars.middleearth.features.world.placed.PlacedBy;
import net.sevenstars.middleearth.features.world.placed.PlacedCommands;
import net.sevenstars.middleearth.features.world.settlement.NpcWorldEdits;

/** The placed-block record: what sets it, what moves and clears it, the command opt-out, and the NPC break gate. */
public class PlacedBlocksTests {
    // A piston pushes within a few ticks; the sand, three blocks up, landed by tick 13 on the last run
    private static final int PISTON_TICKS = 10;
    private static final int FALL_TICKS = 40;

    @GameTest
    public void handPlacedBlocksAreFlagged(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos floor = context.getAbsolutePos(new BlockPos(1, 1, 1));
        context.setBlockState(new BlockPos(1, 1, 1), Blocks.STONE);
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        ItemStack stack = new ItemStack(Items.COBBLESTONE);
        player.setStackInHand(Hand.MAIN_HAND, stack);
        BlockHitResult hit = new BlockHitResult(Vec3d.ofCenter(floor), Direction.UP, floor, false);
        ((BlockItem) Items.COBBLESTONE).place(new ItemPlacementContext(player, Hand.MAIN_HAND, stack, hit));
        BlockPos placed = floor.up();
        context.assertTrue(world.getBlockState(placed).isOf(Blocks.COBBLESTONE), "the block went down");
        context.assertTrue(PlacedBlocks.is(world, placed, PlacedBy.PLAYER), "a hand-placed block is flagged");
        context.assertFalse(PlacedBlocks.is(world, floor, PlacedBy.PLAYER), "the block it sits on is not");
        PlacedBlocks.onBroken(world, placed, world.getBlockState(placed));
        context.assertFalse(PlacedBlocks.isPlaced(world, placed), "breaking it clears the flag");
        context.complete();
    }

    @GameTest
    public void bedsFlagBothHalves(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos floor = context.getAbsolutePos(new BlockPos(2, 1, 2));
        context.setBlockState(new BlockPos(2, 1, 2), Blocks.STONE);
        context.setBlockState(new BlockPos(2, 1, 3), Blocks.STONE);
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        player.setYaw(0);
        ItemStack stack = new ItemStack(Items.RED_BED);
        player.setStackInHand(Hand.MAIN_HAND, stack);
        BlockHitResult hit = new BlockHitResult(Vec3d.ofCenter(floor), Direction.UP, floor, false);
        ((BlockItem) Items.RED_BED).place(new ItemPlacementContext(player, Hand.MAIN_HAND, stack, hit));
        BlockPos foot = floor.up();
        BlockState bed = world.getBlockState(foot);
        context.assertTrue(bed.isOf(Blocks.RED_BED), "the bed went down");
        BlockPos head = foot.offset(bed.get(Properties.HORIZONTAL_FACING));
        context.assertTrue(PlacedBlocks.is(world, foot, PlacedBy.PLAYER) && PlacedBlocks.is(world, head, PlacedBy.PLAYER), "both halves are flagged");
        PlacedBlocks.onBroken(world, foot, bed);
        context.assertFalse(PlacedBlocks.isPlaced(world, head), "breaking one half clears the other");
        context.complete();
    }

    @GameTest
    public void dispensedBlocksAreFlagged(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos at = context.getAbsolutePos(new BlockPos(3, 2, 3));
        ItemStack stack = new ItemStack(Items.OAK_PLANKS);
        ((BlockItem) Items.OAK_PLANKS).place(new AutomaticItemPlacementContext(world, at, Direction.DOWN, stack, Direction.UP));
        context.assertTrue(world.getBlockState(at).isOf(Blocks.OAK_PLANKS), "the block went down");
        context.assertTrue(PlacedBlocks.is(world, at, PlacedBy.PLAYER), "a dispenser's block counts as player-built");
        context.complete();
    }

    @GameTest
    public void pistonsCarryTheFlag(TestContext context) {
        ServerWorld world = context.getWorld();
        context.setBlockState(new BlockPos(1, 2, 4), Blocks.PISTON.getDefaultState().with(PistonBlock.FACING, Direction.EAST));
        context.setBlockState(new BlockPos(2, 2, 4), Blocks.STONE);
        BlockPos from = context.getAbsolutePos(new BlockPos(2, 2, 4));
        BlockPos to = from.east();
        PlacedBlocks.mark(world, from, PlacedBy.PLAYER);
        context.setBlockState(new BlockPos(0, 2, 4), Blocks.REDSTONE_BLOCK);
        context.waitAndRun(PISTON_TICKS, () -> {
            context.assertTrue(world.getBlockState(to).isOf(Blocks.STONE), "the stone was pushed");
            context.assertTrue(PlacedBlocks.is(world, to, PlacedBy.PLAYER), "the flag moved with it");
            context.assertFalse(PlacedBlocks.isPlaced(world, from), "and left the old spot");
            context.complete();
        });
    }

    @GameTest(maxTicks = FALL_TICKS + 20)
    public void fallingBlocksLandWithTheFlag(TestContext context) {
        ServerWorld world = context.getWorld();
        context.setBlockState(new BlockPos(4, 1, 4), Blocks.STONE);
        context.setBlockState(new BlockPos(4, 5, 4), Blocks.SAND);
        BlockPos top = context.getAbsolutePos(new BlockPos(4, 5, 4));
        BlockPos landing = context.getAbsolutePos(new BlockPos(4, 2, 4));
        PlacedBlocks.mark(world, top, PlacedBy.PLAYER);
        FallingBlockEntity falling = FallingBlockEntity.spawnFromBlock(world, top, world.getBlockState(top));
        context.assertFalse(PlacedBlocks.isPlaced(world, top), "the flag leaves the spot it fell from");
        context.assertTrue(falling.isAlive(), "the sand is falling");
        context.waitAndRun(FALL_TICKS, () -> {
            context.assertTrue(world.getBlockState(landing).isOf(Blocks.SAND), "the sand landed");
            context.assertTrue(PlacedBlocks.is(world, landing, PlacedBy.PLAYER), "it landed flagged");
            context.complete();
        });
    }

    @GameTest
    public void commandBuildsCountUnlessSwitchedOff(TestContext context) {
        ServerWorld world = context.getWorld();
        MinecraftServer server = world.getServer();
        ServerCommandSource source = server.getCommandSource().withWorld(world).withSilent();
        BlockPos one = context.getAbsolutePos(new BlockPos(5, 2, 1));
        BlockPos two = context.getAbsolutePos(new BlockPos(6, 2, 1));
        try {
            run(server, source, "setblock " + xyz(one) + " minecraft:stone_bricks");
            context.assertTrue(PlacedBlocks.is(world, one, PlacedBy.PLAYER), "a command build counts by default");
            run(server, source, "fill " + xyz(one) + " " + xyz(one) + " minecraft:air");
            context.assertFalse(PlacedBlocks.isPlaced(world, one), "emptying it by command clears the flag");
            run(server, source, "gamerule middle-earth:record_command_blocks false");
            run(server, source, "setblock " + xyz(two) + " minecraft:stone_bricks");
            context.assertFalse(PlacedBlocks.isPlaced(world, two), "with the rule off, command builds don't count");
        } finally {
            run(server, source, "gamerule middle-earth:record_command_blocks true");
        }
        context.complete();
    }

    @GameTest
    public void placedFeaturesCount(TestContext context) {
        ServerWorld world = context.getWorld();
        MinecraftServer server = world.getServer();
        BlockPos trunk = context.getAbsolutePos(new BlockPos(3, 2, 6));
        // /place feature refuses unless the chunks around the spot are loaded, and a test's neighbours may not be
        int chunkX = ChunkSectionPos.getSectionCoord(trunk.getX());
        int chunkZ = ChunkSectionPos.getSectionCoord(trunk.getZ());
        for (int x = chunkX - 1; x <= chunkX + 1; x++)
            for (int z = chunkZ - 1; z <= chunkZ + 1; z++)
                world.getChunk(x, z);
        // A one-block feature from the test data, so the room around the spot can't make it fail
        run(server, server.getCommandSource().withWorld(world).withSilent(), "place feature middle-earth-test:placed_check_block " + xyz(trunk));
        context.assertTrue(world.getBlockState(trunk).isOf(Blocks.MOSSY_COBBLESTONE), "the feature set its block");
        context.assertTrue(PlacedBlocks.is(world, trunk, PlacedBy.PLAYER), "a feature placed by command counts as built");
        context.assertFalse(PlacedCommands.capturing(), "nothing is still being collected");
        context.complete();
    }

    @GameTest
    public void npcsLeavePlacedBlocksAlone(TestContext context) {
        ServerWorld world = context.getWorld();
        context.setBlockState(new BlockPos(6, 1, 6), Blocks.STONE);
        context.setBlockState(new BlockPos(7, 1, 6), Blocks.STONE);
        context.setBlockState(new BlockPos(6, 1, 7), Blocks.STONE);
        BlockPos natural = context.getAbsolutePos(new BlockPos(6, 1, 6));
        BlockPos players = context.getAbsolutePos(new BlockPos(7, 1, 6));
        BlockPos settlements = context.getAbsolutePos(new BlockPos(6, 1, 7));
        PlacedBlocks.clearAll(world, natural);
        PlacedBlocks.mark(world, players, PlacedBy.PLAYER);
        PlacedBlocks.mark(world, settlements, PlacedBy.SETTLEMENT);
        BlockState stone = Blocks.STONE.getDefaultState();
        context.assertTrue(NpcWorldEdits.mayBreak(world, natural, stone, BlockTags.BASE_STONE_OVERWORLD), "natural stone may be mined");
        context.assertFalse(NpcWorldEdits.mayBreak(world, players, stone, BlockTags.BASE_STONE_OVERWORLD), "a player's stone may not");
        context.assertFalse(NpcWorldEdits.mayBreak(world, settlements, stone, BlockTags.BASE_STONE_OVERWORLD), "a settlement's stone may not be mined");
        context.assertFalse(NpcWorldEdits.mayBreak(world, natural, Blocks.OAK_PLANKS.getDefaultState(), BlockTags.BASE_STONE_OVERWORLD), "only blocks of the tag");
        context.assertTrue(NpcWorldEdits.mayRebuild(world, settlements), "its Builder may rework a settlement's block");
        context.assertFalse(NpcWorldEdits.mayRebuild(world, players), "but never a player's");
        context.complete();
    }

    @GameTest
    public void lookupsNeverCreateARecord(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos pos = context.getAbsolutePos(new BlockPos(7, 3, 7));
        WorldChunk chunk = world.getWorldChunk(pos);
        boolean hadRecord = chunk.getAttached(PlacedBlocks.RECORD) != null;
        PlacedBlocks.is(world, pos, PlacedBy.PLAYER);
        PlacedBlocks.isPlaced(world, pos);
        context.assertEquals(hadRecord, chunk.getAttached(PlacedBlocks.RECORD) != null, "a lookup leaves the chunk as it was");
        if (!hadRecord) {
            PlacedBlocks.mark(world, pos, PlacedBy.PLAYER);
            PlacedBlocks.clearAll(world, pos);
            context.assertTrue(chunk.getAttached(PlacedBlocks.RECORD) == null, "a record emptied again is dropped");
        }
        context.complete();
    }

    private static void run(MinecraftServer server, ServerCommandSource source, String command) {
        server.getCommandManager().parseAndExecute(source, command);
    }

    private static String xyz(BlockPos pos) {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }
}

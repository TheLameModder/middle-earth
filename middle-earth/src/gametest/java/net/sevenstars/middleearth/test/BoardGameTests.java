package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.world.GameMode;
import net.sevenstars.middleearth.features.boardgames.BoardGames;
import net.sevenstars.middleearth.features.boardgames.block.BoardGameBlock;

import java.util.ArrayList;
import java.util.List;

/**
 * The board game rules, run as game tests: turns, legal moves, captures, named throws and winners. Also checks that a
 * board broken at any one of its parts comes back as a single board.
 */
public class BoardGameTests {
    private static final BlockPos BOARD_ORIGIN = new BlockPos(2, 1, 2);
    private static final int MAX_PARTS = 4;

    private static void run(TestContext context, Runnable rules) {
        try {
            rules.run();
        } catch (AssertionError e) {
            context.assertTrue(false, e.getMessage());
        }
        context.complete();
    }

    @GameTest
    public void huntStartPosition(TestContext context) {
        run(context, BoardGameRuleCases::huntStartPosition);
    }

    @GameTest
    public void huntRookMovesAndRestrictedSquares(TestContext context) {
        run(context, BoardGameRuleCases::huntRookMovesAndRestrictedSquares);
    }

    @GameTest
    public void huntCustodialCaptureAndSafeEntry(TestContext context) {
        run(context, BoardGameRuleCases::huntCustodialCaptureAndSafeEntry);
    }

    @GameTest
    public void huntCornerAndArmedKingCapture(TestContext context) {
        run(context, BoardGameRuleCases::huntCornerAndArmedKingCapture);
    }

    @GameTest
    public void huntKingEscapesToCorner(TestContext context) {
        run(context, BoardGameRuleCases::huntKingEscapesToCorner);
    }

    @GameTest
    public void huntKingCapture(TestContext context) {
        run(context, BoardGameRuleCases::huntKingCapture);
    }

    @GameTest
    public void huntRepetitionDraws(TestContext context) {
        run(context, BoardGameRuleCases::huntRepetitionDraws);
    }

    @GameTest
    public void huntSaveRoundTrip(TestContext context) {
        run(context, BoardGameRuleCases::huntSaveRoundTrip);
    }

    @GameTest
    public void soldiersCaptureAndLeaderImmunity(TestContext context) {
        run(context, BoardGameRuleCases::soldiersCaptureAndLeaderImmunity);
    }

    @GameTest
    public void soldiersBlockedSideLoses(TestContext context) {
        run(context, BoardGameRuleCases::soldiersBlockedSideLoses);
    }

    @GameTest
    public void merelsBoardShape(TestContext context) {
        run(context, BoardGameRuleCases::merelsBoardShape);
    }

    @GameTest
    public void merelsMillRemovesAndProtects(TestContext context) {
        run(context, BoardGameRuleCases::merelsMillRemovesAndProtects);
    }

    @GameTest
    public void merelsFlyingAndLoss(TestContext context) {
        run(context, BoardGameRuleCases::merelsFlyingAndLoss);
    }

    @GameTest
    public void sowingBasicAndCapture(TestContext context) {
        run(context, BoardGameRuleCases::sowingBasicAndCapture);
    }

    @GameTest
    public void sowingGrandSlamAndFeeding(TestContext context) {
        run(context, BoardGameRuleCases::sowingGrandSlamAndFeeding);
    }

    @GameTest
    public void sowingSkipsOriginOnLaps(TestContext context) {
        run(context, BoardGameRuleCases::sowingSkipsOriginOnLaps);
    }

    @GameTest
    public void sowingWinAndEnd(TestContext context) {
        run(context, BoardGameRuleCases::sowingWinAndEnd);
    }

    @GameTest
    public void knucklebonesNamedThrows(TestContext context) {
        run(context, BoardGameRuleCases::knucklebonesNamedThrows);
    }

    @GameTest
    public void knucklebonesTurnsAndDogs(TestContext context) {
        run(context, BoardGameRuleCases::knucklebonesTurnsAndDogs);
    }

    @GameTest
    public void knucklebonesWinAfterFullRound(TestContext context) {
        run(context, BoardGameRuleCases::knucklebonesWinAfterFullRound);
    }

    @GameTest
    public void knucklebonesThrowOff(TestContext context) {
        run(context, BoardGameRuleCases::knucklebonesThrowOff);
    }

    @GameTest
    public void damagedSavesReset(TestContext context) {
        run(context, BoardGameRuleCases::damagedSavesReset);
    }

    // breaking the near part or the far part takes the whole board down, and only one board drops
    @GameTest
    public void boardsDropOnceWhicheverPartBreaks(TestContext context) {
        for (BoardGameBlock board : BoardGames.BOARDS) {
            String name = Registries.BLOCK.getId(board).getPath();
            for (boolean farPart : new boolean[]{false, true}) {
                List<BlockPos> parts = placeBoard(context, board);
                context.assertTrue(parts.size() > 1, name + " places more than one part");
                BlockPos broken = farPart ? parts.getLast() : parts.getFirst();
                int boards = breakAndCount(context, broken, board.asItem());
                ServerWorld world = context.getWorld();
                context.assertTrue(parts.stream().allMatch(p -> world.getBlockState(p).isAir()), name + " leaves no parts behind");
                context.assertTrue(boards == 1, name + " broken at part " + parts.indexOf(broken) + " gives " + boards + " boards, not 1");
            }
        }
        context.complete();
    }

    // places the board as a player would, on stone, and returns the absolute position of each part it put down
    private static List<BlockPos> placeBoard(TestContext context, BoardGameBlock board) {
        ServerWorld world = context.getWorld();
        BlockPos origin = context.getAbsolutePos(BOARD_ORIGIN);
        for (int part = 0; part < MAX_PARTS; part++) {
            world.setBlockState(BoardGameBlock.partPos(origin, Direction.SOUTH, part).down(), Blocks.STONE.getDefaultState());
        }
        BlockState state = board.getDefaultState();
        world.setBlockState(origin, state);
        board.onPlaced(world, origin, state, null, ItemStack.EMPTY);
        List<BlockPos> parts = new ArrayList<>();
        for (int part = 0; part < MAX_PARTS; part++) {
            BlockPos at = BoardGameBlock.partPos(origin, Direction.SOUTH, part);
            if (world.getBlockState(at).isOf(board)) parts.add(at);
        }
        return parts;
    }

    // breaks one part as a survival player and counts the boards that land nearby
    private static int breakAndCount(TestContext context, BlockPos at, Item board) {
        ServerWorld world = context.getWorld();
        Box around = new Box(at).expand(3);
        world.getEntitiesByClass(ItemEntity.class, around, item -> true).forEach(ItemEntity::discard);
        ServerPlayerEntity player = context.createMockCreativeServerPlayerInWorld();
        player.changeGameMode(GameMode.SURVIVAL);
        player.interactionManager.tryBreakBlock(at);
        MockPlayers.logOut(context, player);
        int boards = 0;
        for (ItemEntity item : world.getEntitiesByClass(ItemEntity.class, around, item -> true)) {
            if (item.getStack().isOf(board)) boards += item.getStack().getCount();
            item.discard();
        }
        return boards;
    }
}

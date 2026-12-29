package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.ruinworks.station.RuinBlock;
import net.sevenstars.middleearth.features.ruinworks.station.RuinStage;
import net.sevenstars.middleearth.features.ruinworks.station.RuinStation;
import net.sevenstars.middleearth.features.ruinworks.station.RuinStations;
import net.sevenstars.middleearth.features.ruinworks.station.RuinedAnvilBlock;
import net.sevenstars.middleearth.features.ruinworks.station.RuinedForgeBlock;
import net.sevenstars.middleearth.features.ruinworks.station.RuinedFoundryBlock;
import net.sevenstars.middleearth.features.smithing.SmithingBlocks;
import net.sevenstars.middleearth.features.smithing.block.crucible.CrucibleBlock;
import net.sevenstars.middleearth.features.smithing.block.crucible.CrucibleBlockEntity;
import net.sevenstars.middleearth.features.smithing.block.crucible.CruciblePart;
import net.sevenstars.middleearth.features.smithing.block.forge.ForgeBlock;
import net.sevenstars.middleearth.features.smithing.block.forge.ForgePart;

import java.util.Map;

/**
 * Ruined stations end to end: every ruin has its repair data naming the right working station, each stage takes only
 * its own whole set of inputs (a part set takes nothing), the last repair swaps in the working station facing the
 * same way, a ruined anvil is finished by hammer blows, a ruined foundry won't rebuild its hoist into a filled cell,
 * and breaking any cell takes the whole ruin and drops its salvage once, and only to a pickaxe.
 */
public class RuinStationTests {
    private static final BlockPos AT = new BlockPos(2, 1, 2);
    private static final int HAMMER_BLOWS = 6;

    @GameTest
    public void everyRuinHasItsRepair(TestContext context) {
        Map<Block, Block> results = Map.of(
            RuinStations.RUINED_ELVEN_FORGE, SmithingBlocks.ELVEN_FORGE,
            RuinStations.RUINED_DWARVEN_FORGE, SmithingBlocks.DWARVEN_FORGE,
            RuinStations.RUINED_ELVEN_TREATED_ANVIL, SmithingBlocks.ELVEN_TREATED_ANVIL,
            RuinStations.RUINED_DWARVEN_TREATED_ANVIL, SmithingBlocks.DWARVEN_TREATED_ANVIL,
            RuinStations.RUINED_ELVEN_FOUNDRY, SmithingBlocks.ELVEN_FOUNDRY,
            RuinStations.RUINED_DWARVEN_FOUNDRY, SmithingBlocks.DWARVEN_FOUNDRY);
        for (Block ruin : RuinStations.ALL) {
            RuinStation station = RuinStation.of(context.getWorld().getRegistryManager(), ruin).orElse(null);
            context.assertTrue(station != null, ruin + " has repair data");
            context.assertTrue(station.result() == results.get(ruin), ruin + " becomes " + results.get(ruin));
        }
        context.complete();
    }

    @GameTest
    public void aForgeIsPatchedThenFinished(TestContext context) {
        BlockState ruin = RuinStations.RUINED_ELVEN_FORGE.getDefaultState().with(RuinBlock.FACING, Direction.EAST);
        context.setBlockState(AT, ruin);
        context.setBlockState(AT.up(), ruin.with(RuinedForgeBlock.UPPER, true));
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        give(player, Items.STONE_BRICKS, 6);
        give(player, Items.CLAY_BALL, 1);
        use(context, AT.up(), player, Items.STONE_BRICKS);
        context.expectBlockProperty(AT, RuinBlock.STAGE, RuinStage.CRACKED);
        context.assertEquals(6, player.getInventory().count(Items.STONE_BRICKS), "a part set takes nothing");
        give(player, Items.CLAY_BALL, 1);
        use(context, AT.up(), player, Items.STONE_BRICKS);
        context.expectBlockProperty(AT, RuinBlock.STAGE, RuinStage.PATCHED);
        context.expectBlockProperty(AT.up(), RuinBlock.STAGE, RuinStage.PATCHED);
        context.assertEquals(0, player.getInventory().count(Items.STONE_BRICKS) + player.getInventory().count(Items.CLAY_BALL),
            "the whole set is taken");
        give(player, item("edhel_steel_ingot"), 2);
        give(player, item("edhel_steel_nugget"), 4);
        use(context, AT, player, item("edhel_steel_nugget"));
        BlockState bottom = context.getBlockState(AT), top = context.getBlockState(AT.up());
        context.assertTrue(bottom.isOf(SmithingBlocks.ELVEN_FORGE) && bottom.get(ForgeBlock.PART) == ForgePart.BOTTOM
            && top.isOf(SmithingBlocks.ELVEN_FORGE) && top.get(ForgeBlock.PART) == ForgePart.TOP, "a whole Elven Forge stands there");
        context.assertTrue(bottom.get(ForgeBlock.FACING) == Direction.EAST && !bottom.get(ForgeBlock.LIT), "facing the same way, unlit");
        context.complete();
    }

    @GameTest
    public void anAnvilIsFinishedByHammerBlows(TestContext context) {
        context.setBlockState(AT, RuinStations.RUINED_DWARVEN_TREATED_ANVIL.getDefaultState().with(RuinBlock.FACING, Direction.WEST));
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        give(player, item("khazad_steel_ingot"), 4);
        use(context, AT, player, item("khazad_steel_ingot"));
        context.expectBlockProperty(AT, RuinBlock.STAGE, RuinStage.PATCHED);
        ItemStack hammer = new ItemStack(item("dwarven_smithing_hammer"));
        player.setStackInHand(Hand.MAIN_HAND, hammer);
        for (int blow = 1; blow < HAMMER_BLOWS; blow++) useHeld(context, AT, player);
        context.expectBlockProperty(AT, RuinedAnvilBlock.BLOWS, HAMMER_BLOWS - 1);
        useHeld(context, AT, player);
        BlockState anvil = context.getBlockState(AT);
        context.assertTrue(anvil.isOf(SmithingBlocks.DWARVEN_TREATED_ANVIL) && anvil.get(RuinBlock.FACING) == Direction.WEST,
            "the sixth blow gives a Dwarven Treated Anvil facing the same way");
        context.assertEquals(HAMMER_BLOWS, hammer.getDamage(), "each blow wears the hammer by one");
        context.complete();
    }

    @GameTest
    public void aFoundryRebuildsItsHoistOnlyIntoClearCells(TestContext context) {
        BlockState hearth = RuinStations.RUINED_ELVEN_FOUNDRY.getDefaultState().with(RuinBlock.FACING, Direction.SOUTH);
        // facing south the row runs east: hearth, flue, bench
        context.setBlockState(AT, hearth);
        context.setBlockState(AT.east(), hearth.with(RuinedFoundryBlock.CELL, RuinedFoundryBlock.Cell.FLUE));
        context.setBlockState(AT.east(2), hearth.with(RuinedFoundryBlock.CELL, RuinedFoundryBlock.Cell.BENCH));
        context.setBlockState(AT.up(2), Blocks.STONE);
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        give(player, item("smooth_diorite"), 8);
        give(player, Items.BRICK, 4);
        give(player, Items.IRON_CHAIN, 2);
        use(context, AT.east(2), player, Items.BRICK);
        context.expectBlockProperty(AT, RuinBlock.STAGE, RuinStage.CRACKED);
        context.assertEquals(8, player.getInventory().count(item("smooth_diorite")), "a refused repair takes nothing");
        context.setBlockState(AT.up(2), Blocks.AIR);
        use(context, AT.east(2), player, Items.BRICK);
        context.expectBlockProperty(AT.up(), RuinedFoundryBlock.CELL, RuinedFoundryBlock.Cell.HOIST_LOW);
        context.expectBlockProperty(AT.up(2), RuinedFoundryBlock.CELL, RuinedFoundryBlock.Cell.HOIST_HIGH);
        give(player, item("crucible"), 1);
        give(player, item("edhel_steel_ingot"), 2);
        give(player, item("edhel_steel_nugget"), 4);
        use(context, AT.up(), player, item("crucible"));
        BlockState working = context.getBlockState(AT);
        context.assertTrue(working.isOf(SmithingBlocks.ELVEN_FOUNDRY) && working.get(CrucibleBlock.FACING) == Direction.SOUTH,
            "an Elven Foundry facing south");
        // checked in world positions: the test context's relative positions turn half round even in an unturned test
        ServerWorld world = context.getWorld();
        for (CruciblePart part : CruciblePart.values()) {
            BlockPos at = CrucibleBlock.partPos(context.getAbsolutePos(AT), Direction.SOUTH, part);
            context.assertTrue(world.getBlockState(at).isOf(SmithingBlocks.ELVEN_FOUNDRY), part.asString() + " is in place");
        }
        context.getBlockEntity(AT, CrucibleBlockEntity.class);  // fails the test if the hearth has no block entity
        context.complete();
    }

    @GameTest
    public void breakingAnyCellDropsTheSalvageOnce(TestContext context) {
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        player.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
        breakForgeTop(context, player);
        context.expectBlock(Blocks.AIR, AT);
        context.expectBlock(Blocks.AIR, AT.up());
        context.assertEquals(1, dropped(context, item("khazad_steel_nugget")), "the salvage drops once");
        int bricks = dropped(context, Items.STONE_BRICKS);
        context.assertTrue(bricks >= 2 && bricks <= 3, "a cracked forge gives back 2 to 3 stone bricks, not " + bricks);
        context.getEntitiesAround(EntityType.ITEM, AT, 3).forEach(ItemEntity::discard);
        player.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
        breakForgeTop(context, player);
        context.assertEquals(0, dropped(context, item("khazad_steel_nugget")), "broken by hand it drops nothing");
        context.complete();
    }

    /** Sets a cracked Dwarven forge ruin and breaks its upper cell as a player's mining would. */
    private static void breakForgeTop(TestContext context, PlayerEntity player) {
        BlockState ruin = RuinStations.RUINED_DWARVEN_FORGE.getDefaultState();
        context.setBlockState(AT, ruin);
        context.setBlockState(AT.up(), ruin.with(RuinedForgeBlock.UPPER, true));
        ServerWorld world = context.getWorld();
        BlockPos top = context.getAbsolutePos(AT.up());
        BlockState state = world.getBlockState(top);
        state.getBlock().onBreak(world, top, state, player);
        world.removeBlock(top, false);
    }

    private static int dropped(TestContext context, Item item) {
        int count = 0;
        for (ItemEntity drop : context.getEntitiesAround(EntityType.ITEM, AT, 3)) {
            if (drop.getStack().isOf(item)) count += drop.getStack().getCount();
        }
        return count;
    }

    private static Item item(String name) {
        return Registries.ITEM.get(MiddleEarth.id(name));
    }

    private static void give(PlayerEntity player, Item item, int count) {
        player.getInventory().insertStack(new ItemStack(item, count));
    }

    /** Selects the hotbar slot holding an item and right-clicks a cell with it. */
    private static void use(TestContext context, BlockPos cell, PlayerEntity player, Item item) {
        player.getInventory().setSelectedSlot(player.getInventory().getSlotWithStack(new ItemStack(item)));
        useHeld(context, cell, player);
    }

    private static void useHeld(TestContext context, BlockPos cell, PlayerEntity player) {
        BlockPos at = context.getAbsolutePos(cell);
        context.getBlockState(cell).onUseWithItem(player.getMainHandStack(), context.getWorld(), player, Hand.MAIN_HAND,
            new BlockHitResult(Vec3d.ofCenter(at), Direction.UP, at, false));
    }
}

package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.TestContext;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.sevenstars.middleearth.features.cooking.brew.BrewBlocks;
import net.sevenstars.middleearth.features.cooking.brew.BrewItems;
import net.sevenstars.middleearth.features.cooking.brew.SetDrinksBlock;
import net.sevenstars.middleearth.features.cooking.brew.SetDrinksBlockEntity;

/**
 * Setting vessels down: a large vessel (decanter, wide bottle) takes a block to itself in the middle, no quarter vessel
 * joins it and it can't join quarter vessels, and picking it up clears the block.
 */
public class SetDrinksTests {
    private static final BlockPos TABLE = new BlockPos(1, 1, 1);
    private static final BlockPos DRINKS = TABLE.up();

    @GameTest
    public void largeVesselsAreTagged(TestContext context) {
        context.assertTrue(SetDrinksBlock.isLarge(new ItemStack(BrewItems.WIDE_BOTTLE)), "the wide bottle is a large vessel");
        context.assertTrue(SetDrinksBlock.isLarge(new ItemStack(BrewItems.DECANTER)), "the decanter is a large vessel");
        context.assertFalse(SetDrinksBlock.isLarge(new ItemStack(BrewItems.WOODEN_TANKARD)), "the tankard fits a quarter");
        context.assertFalse(SetDrinksBlock.isLarge(new ItemStack(BrewItems.WINE_BOTTLE)), "the wine bottle fits a quarter");
        context.complete();
    }

    @GameTest
    public void smallVesselsAreTagged(TestContext context) {
        for (Item vessel : new Item[]{BrewItems.WOODEN_TANKARD, BrewItems.ROPE_TANKARD, BrewItems.IRON_TANKARD, BrewItems.WOODEN_CUP,
            BrewItems.CERAMIC_CUP, BrewItems.COPPER_CUP, BrewItems.SILVER_CUP, BrewItems.GOLD_CUP, BrewItems.WINE_GLASS})
            context.assertTrue(SetDrinksBlock.isSmall(new ItemStack(vessel)), vessel + " is drawn at its held scale");
        for (Item vessel : new Item[]{BrewItems.WINE_BOTTLE, BrewItems.WIDE_BOTTLE, BrewItems.DECANTER})
            context.assertFalse(SetDrinksBlock.isSmall(new ItemStack(vessel)), vessel + " is drawn at full size");
        context.complete();
    }

    @GameTest
    public void largeVesselTakesTheWholeBlock(TestContext context) {
        context.setBlockState(TABLE, Blocks.STONE.getDefaultState());
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        // set down on the table top's north-east quarter: a large vessel still goes in slot 0, drawn in the middle
        context.assertTrue(setDown(context, player, TABLE, 0.8, 0.2, BrewItems.WIDE_BOTTLE).isAccepted(), "the wide bottle sets down");
        BlockState state = context.getBlockState(DRINKS);
        context.assertTrue(state.isOf(BrewBlocks.SET_DRINKS) && state.get(SetDrinksBlock.LARGE), "the block holds a large vessel");
        context.assertTrue(state.get(SetDrinksBlock.SLOTS[0]) && !state.get(SetDrinksBlock.SLOTS[1]), "the large vessel is in slot 0");

        ItemStack cup = new ItemStack(BrewItems.WOODEN_CUP);
        player.setStackInHand(Hand.MAIN_HAND, cup);
        ActionResult joined = SetDrinksBlock.setDown(use(context, player, DRINKS, 0.8, 0.8));
        context.assertTrue(joined == ActionResult.FAIL && cup.getCount() == 1, "a cup can't join a large vessel, and stays in hand");
        context.complete();
    }

    @GameTest
    public void largeVesselNeedsAnEmptyBlock(TestContext context) {
        context.setBlockState(TABLE, Blocks.STONE.getDefaultState());
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        setDown(context, player, TABLE, 0.2, 0.2, BrewItems.WOODEN_TANKARD);
        context.assertFalse(context.getBlockState(DRINKS).get(SetDrinksBlock.LARGE), "a tankard leaves the block quartered");

        ItemStack decanter = new ItemStack(BrewItems.DECANTER);
        player.setStackInHand(Hand.MAIN_HAND, decanter);
        ActionResult joined = SetDrinksBlock.setDown(use(context, player, DRINKS, 0.8, 0.8));
        context.assertTrue(joined == ActionResult.FAIL && decanter.getCount() == 1, "a decanter can't join a quarter vessel");
        context.complete();
    }

    @GameTest
    public void pickingUpTheLargeVesselClearsTheBlock(TestContext context) {
        context.setBlockState(TABLE, Blocks.STONE.getDefaultState());
        // only a server player is handed items
        ServerPlayerEntity player = context.createMockCreativeServerPlayerInWorld();
        setDown(context, player, TABLE, 0.5, 0.5, BrewItems.DECANTER);
        player.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
        player.setSneaking(true);
        // a hit anywhere on the block means the large vessel
        BlockState state = context.getBlockState(DRINKS);
        state.onUse(context.getWorld(), player, hit(context, DRINKS, 0.9, 0.9));
        MockPlayers.logOut(context, player);
        context.assertTrue(context.getBlockState(DRINKS).isAir(), "the block goes with its only vessel");
        context.assertTrue(player.getInventory().contains(new ItemStack(BrewItems.DECANTER)), "the decanter comes back to hand");
        context.assertFalse(context.getWorld().getBlockEntity(context.getAbsolutePos(DRINKS)) instanceof SetDrinksBlockEntity, "no block entity is left");
        context.complete();
    }

    private static ActionResult setDown(TestContext context, PlayerEntity player, BlockPos on, double x, double z, Item vessel) {
        player.setStackInHand(Hand.MAIN_HAND, new ItemStack(vessel));
        return SetDrinksBlock.setDown(use(context, player, on, x, z));
    }

    private static ItemUsageContext use(TestContext context, PlayerEntity player, BlockPos on, double x, double z) {
        return new ItemUsageContext(player, Hand.MAIN_HAND, hit(context, on, x, z));
    }

    /** A hit on the top face of a block, at a share of its width along x and z. */
    private static BlockHitResult hit(TestContext context, BlockPos on, double x, double z) {
        BlockPos at = context.getAbsolutePos(on);
        return new BlockHitResult(new Vec3d(at.getX() + x, at.getY() + 1, at.getZ() + z), Direction.UP, at, false);
    }
}

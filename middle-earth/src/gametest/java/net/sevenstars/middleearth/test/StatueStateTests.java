package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.BlockStateComponent;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.world.GameMode;
import net.sevenstars.middleearth.block.registration.DecorativeBlockRegistryME;
import net.sevenstars.middleearth.block.special.statues.StatueBlock;
import net.sevenstars.middleearth.block.special.statues.StatueCondition;
import net.sevenstars.middleearth.features.smithing.SmithingItems;
import net.sevenstars.middleearth.item.ToolItemsME;

import java.util.List;

/**
 * Statues worn down and weathered in place: the chisel steps one condition at a time and stops at the stump, moss and
 * shears add and clear moss without making moss, a brush ages a statue in one click, a stump stands alone, and a
 * statue drops once, keeping its state, whichever half is mined. A stray top half never writes over the block below.
 */
public class StatueStateTests {
    private static final BlockPos AT = new BlockPos(1, 1, 1);

    @GameTest
    public void conditionsRunIntactToBroken(TestContext context) {
        context.assertTrue(StatueCondition.INTACT.next() == StatueCondition.CRACKED, "intact wears to cracked");
        context.assertTrue(StatueCondition.CRACKED.next() == StatueCondition.RUINED, "cracked wears to ruined");
        context.assertTrue(StatueCondition.RUINED.next() == StatueCondition.BROKEN, "ruined wears to broken");
        context.assertTrue(StatueCondition.BROKEN.next() == StatueCondition.BROKEN && StatueCondition.BROKEN.isLast(), "broken is the end");
        for (StatueCondition c : StatueCondition.values())
            context.assertTrue(c.hasUpperHalf() == (c != StatueCondition.BROKEN), c + " upper half");
        context.complete();
    }

    @GameTest
    public void chiselWearsDownToAStumpAndStops(TestContext context) {
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        ItemStack chisel = new ItemStack(ToolItemsME.STEEL_CHISEL);
        player.setStackInHand(Hand.MAIN_HAND, chisel);
        placeStatue(context, DecorativeBlockRegistryME.GALONN_STATUE);
        StatueCondition[] expected = {StatueCondition.CRACKED, StatueCondition.RUINED, StatueCondition.BROKEN};
        for (int stroke = 0; stroke < expected.length; stroke++) {
            // strike the top half while there is one, so both halves have to follow
            BlockPos hit = stroke < 2 ? AT.up() : AT;
            context.assertTrue(use(context, player, hit) == ActionResult.SUCCESS, "stroke " + (stroke + 1) + " took");
            context.assertTrue(lower(context).get(StatueBlock.CONDITION) == expected[stroke], "after stroke " + (stroke + 1) + ": " + lower(context));
        }
        context.assertTrue(context.getBlockState(AT.up()).isAir(), "the stump has no top: " + context.getBlockState(AT.up()));
        context.assertTrue(use(context, player, AT) == ActionResult.PASS_TO_DEFAULT_BLOCK_ACTION, "a stump takes no fourth stroke");
        context.assertTrue(lower(context).get(StatueBlock.CONDITION) == StatueCondition.BROKEN, "still a stump");
        context.assertTrue(chisel.getDamage() == 3, "one durability a stroke, got " + chisel.getDamage());
        context.assertTrue(itemsAround(context).isEmpty(), "chiselling dropped " + itemsAround(context));
        context.complete();
    }

    @GameTest
    public void mossGrowsAndShearsClearItWithoutMakingMoss(TestContext context) {
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        placeStatue(context, DecorativeBlockRegistryME.NOLDORIN_STATUE);
        ItemStack moss = new ItemStack(Items.MOSS_BLOCK, 2);
        player.setStackInHand(Hand.MAIN_HAND, moss);
        use(context, player, AT);
        context.assertTrue(lower(context).get(StatueBlock.MOSSY) && upper(context).get(StatueBlock.MOSSY), "both halves mossy");
        context.assertTrue(moss.getCount() == 1, "one moss used, " + moss.getCount() + " left");
        context.assertTrue(use(context, player, AT) == ActionResult.PASS_TO_DEFAULT_BLOCK_ACTION, "moss on moss does nothing");
        context.assertTrue(moss.getCount() == 1, "no moss used on a mossy statue");

        ItemStack shears = new ItemStack(Items.SHEARS);
        player.setStackInHand(Hand.MAIN_HAND, shears);
        use(context, player, AT.up());
        context.assertTrue(!lower(context).get(StatueBlock.MOSSY) && !upper(context).get(StatueBlock.MOSSY), "shears cleared the moss");
        context.assertTrue(shears.getDamage() == 1, "shears lost one durability");
        context.assertTrue(itemsAround(context).isEmpty(), "shearing dropped " + itemsAround(context));
        context.complete();
    }

    @GameTest
    public void brushAgesInOneClick(TestContext context) {
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        placeStatue(context, DecorativeBlockRegistryME.TUFF_STATUE);
        ItemStack brush = new ItemStack(Items.BRUSH);
        player.setStackInHand(Hand.MAIN_HAND, brush);
        context.assertTrue(use(context, player, AT) == ActionResult.SUCCESS, "the brush took");
        context.assertTrue(lower(context).get(StatueBlock.AGED) && upper(context).get(StatueBlock.AGED), "both halves aged");
        context.assertTrue(!player.isUsingItem(), "the brush is not held brushing");
        context.assertTrue(brush.getDamage() == 1, "brush lost one durability");
        context.complete();
    }

    @GameTest
    public void orphanTopHalfNeverOverwritesTheBlockBelow(TestContext context) {
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        ItemStack chisel = new ItemStack(ToolItemsME.STEEL_CHISEL);
        player.setStackInHand(Hand.MAIN_HAND, chisel);
        context.setBlockState(AT, Blocks.STONE);
        BlockState orphan = DecorativeBlockRegistryME.GALONN_STATUE.getDefaultState().with(StatueBlock.HALF, DoubleBlockHalf.UPPER);
        context.getWorld().setBlockState(context.getAbsolutePos(AT.up()), orphan, Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
        context.assertTrue(use(context, player, AT.up()) == ActionResult.PASS_TO_DEFAULT_BLOCK_ACTION, "the orphan took the chisel");
        context.assertTrue(context.getBlockState(AT).isOf(Blocks.STONE), "the stone below became " + context.getBlockState(AT));
        context.assertTrue(chisel.getDamage() == 0, "the chisel wore on nothing");
        context.complete();
    }

    @GameTest
    public void stumpStandsAloneThroughNeighbourUpdates(TestContext context) {
        BlockState stump = DecorativeBlockRegistryME.BASALT_STATUE.getDefaultState().with(StatueBlock.CONDITION, StatueCondition.BROKEN);
        context.setBlockState(AT, stump);
        context.setBlockState(AT.up(), Blocks.STONE);
        context.setBlockState(AT.up(), Blocks.AIR);
        context.setBlockState(AT.east(), Blocks.STONE);
        context.assertTrue(context.getBlockState(AT).equals(stump), "the stump went: " + context.getBlockState(AT));
        context.complete();
    }

    @GameTest
    public void untouchedStatueDropsAPlainStack(TestContext context) {
        placeStatue(context, DecorativeBlockRegistryME.GALONN_STATUE);
        List<ItemStack> drops = drops(context, AT);
        context.assertTrue(drops.size() == 1 && drops.getFirst().isOf(DecorativeBlockRegistryME.GALONN_STATUE.asItem()), "dropped " + drops);
        context.assertTrue(!drops.getFirst().contains(DataComponentTypes.BLOCK_STATE), "a plain statue stacks with a crafted one: " + drops.getFirst().getComponents());
        context.complete();
    }

    @GameTest
    public void wornStatueDropsAndPlacesBackTheSame(TestContext context) {
        BlockState worn = DecorativeBlockRegistryME.DIORITE_STATUE.getDefaultState()
                .with(StatueBlock.CONDITION, StatueCondition.RUINED).with(StatueBlock.AGED, true).with(StatueBlock.MOSSY, true);
        context.setBlockState(AT, worn);
        context.setBlockState(AT.up(), worn.with(StatueBlock.HALF, DoubleBlockHalf.UPPER));
        List<ItemStack> drops = drops(context, AT);
        context.assertTrue(drops.size() == 1, "dropped " + drops);
        BlockStateComponent kept = drops.getFirst().get(DataComponentTypes.BLOCK_STATE);
        context.assertTrue(kept != null, "the drop kept no state");
        BlockState placed = kept.applyToState(DecorativeBlockRegistryME.DIORITE_STATUE.getDefaultState());
        context.assertTrue(placed.get(StatueBlock.CONDITION) == StatueCondition.RUINED && placed.get(StatueBlock.AGED) && placed.get(StatueBlock.MOSSY),
                "places back as " + placed);
        context.assertTrue(drops.getFirst().contains(DataComponentTypes.ITEM_NAME), "a ruined statue is named for it");
        context.assertTrue(drops(context, AT.up()).isEmpty(), "the top half drops nothing of its own");
        context.complete();
    }

    @GameTest
    public void statueDropsOnceFromEitherHalf(TestContext context) {
        ServerWorld world = context.getWorld();
        for (BlockPos mined : new BlockPos[]{AT, AT.up()}) {
            placeStatue(context, DecorativeBlockRegistryME.PUMICE_STATUE);
            world.breakBlock(context.getAbsolutePos(mined), true);
            context.assertTrue(context.getBlockState(AT).isAir() && context.getBlockState(AT.up()).isAir(), "both halves went");
            List<ItemEntity> items = itemsAround(context);
            int count = items.stream().mapToInt(e -> e.getStack().getCount()).sum();
            context.assertTrue(count == 1, "mining the " + (mined.equals(AT) ? "bottom" : "top") + " dropped " + count);
            items.forEach(ItemEntity::discard);
        }
        context.complete();
    }

    @GameTest
    public void medgonSpikeAndTheHammerLeaveStatuesAlone(TestContext context) {
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        player.setStackInHand(Hand.MAIN_HAND, new ItemStack(ToolItemsME.STEEL_CHISEL));
        placeStatue(context, DecorativeBlockRegistryME.MEDGON_SPIKE);
        context.assertTrue(use(context, player, AT) == ActionResult.PASS_TO_DEFAULT_BLOCK_ACTION, "the spike took the chisel");
        context.assertTrue(lower(context).get(StatueBlock.CONDITION) == StatueCondition.INTACT, "the spike wore down");

        // with a hammer in the main hand the use belongs to stone carving, not to the statue
        placeStatue(context, DecorativeBlockRegistryME.GALONN_STATUE);
        player.setStackInHand(Hand.MAIN_HAND, new ItemStack(SmithingItems.COPPER_SMITHING_HAMMER));
        player.setStackInHand(Hand.OFF_HAND, new ItemStack(ToolItemsME.STEEL_CHISEL));
        context.assertTrue(use(context, player, AT) == ActionResult.PASS_TO_DEFAULT_BLOCK_ACTION, "the statue took the hammer");
        context.complete();
    }

    private static void placeStatue(TestContext context, Block statue) {
        BlockState lower = statue.getDefaultState();
        context.setBlockState(AT, lower);
        context.setBlockState(AT.up(), lower.with(StatueBlock.HALF, DoubleBlockHalf.UPPER));
    }

    private static ActionResult use(TestContext context, PlayerEntity player, BlockPos rel) {
        BlockPos pos = context.getAbsolutePos(rel);
        BlockState state = context.getWorld().getBlockState(pos);
        return state.onUseWithItem(player.getMainHandStack(), context.getWorld(), player, Hand.MAIN_HAND,
                new BlockHitResult(pos.toCenterPos(), Direction.NORTH, pos, false));
    }

    private static BlockState lower(TestContext context) {
        return context.getBlockState(AT);
    }

    private static BlockState upper(TestContext context) {
        return context.getBlockState(AT.up());
    }

    private static List<ItemStack> drops(TestContext context, BlockPos rel) {
        BlockPos pos = context.getAbsolutePos(rel);
        return Block.getDroppedStacks(context.getWorld().getBlockState(pos), context.getWorld(), pos, null, null,
                new ItemStack(Items.IRON_PICKAXE));
    }

    private static List<ItemEntity> itemsAround(TestContext context) {
        BlockPos pos = context.getAbsolutePos(AT);
        return context.getWorld().getEntitiesByClass(ItemEntity.class, new Box(pos).expand(3), e -> true);
    }
}

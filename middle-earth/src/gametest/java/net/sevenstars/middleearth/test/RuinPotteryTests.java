package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.DecoratedPotBlock;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.BlockStateComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.recipe.RecipeType;
import net.minecraft.recipe.book.CraftingRecipeCategory;
import net.minecraft.recipe.input.CraftingRecipeInput;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.sevenstars.middleearth.block.registration.DecorativeBlockRegistryME;
import net.sevenstars.middleearth.block.special.pots.MendedPotBlock;
import net.sevenstars.middleearth.features.ruinworks.BrokenVesselBlock;
import net.sevenstars.middleearth.features.ruinworks.MendVesselRecipe;
import net.sevenstars.middleearth.features.ruinworks.RuinVessel;
import net.sevenstars.middleearth.features.ruinworks.RuinWorks;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Ruin pottery end to end: every broken vessel has its data, shards set back in place mend it, a broken vessel keeps
 * its count when broken and set down again, the grid mends and starts pots without ever losing a shard, a full
 * ring of Dwarven shards makes a mended Dwarven Vase, and only a mended pot cracks back into shards.
 */
public class RuinPotteryTests {
    private static final BlockPos VESSEL = new BlockPos(1, 2, 1);

    @GameTest
    public void everyBrokenVesselHasItsData(TestContext context) {
        ServerWorld world = context.getWorld();
        for (BrokenVesselBlock broken : RuinWorks.BROKEN) {
            context.assertTrue(RuinVessel.ofBroken(world.getRegistryManager(), broken).isPresent(), broken + " has vessel data");
        }
        RuinVessel urn = RuinVessel.ofShard(world.getRegistryManager(), RuinWorks.CARDOLAN_POTTERY_SHARD).orElseThrow();
        context.assertTrue(urn.mended() == RuinWorks.BURIAL_URN && urn.shards() == 12, "Cardolan shards mend the twelve-shard Burial Urn");
        context.complete();
    }

    @GameTest
    public void shardsSetInPlaceMendTheVessel(TestContext context) {
        ServerWorld world = context.getWorld();
        context.setBlockState(VESSEL.down(), Blocks.STONE.getDefaultState());
        context.setBlockState(VESSEL, RuinWorks.BROKEN_DWARVEN_VASE.getDefaultState().with(BrokenVesselBlock.SHARDS, 6));
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        ItemStack shards = new ItemStack(RuinWorks.DWARVEN_POTTERY_SHARD, 3);
        use(context, player, shards);
        context.assertEquals(7, context.getBlockState(VESSEL).get(BrokenVesselBlock.SHARDS), "one shard goes in per use");
        use(context, player, shards);
        BlockState mended = context.getBlockState(VESSEL);
        context.assertTrue(mended.isOf(DecorativeBlockRegistryME.DWARVEN_VASE) && mended.get(MendedPotBlock.MENDED),
            "the last shard makes a mended Dwarven Vase");
        context.assertEquals(1, shards.getCount(), "only the shards used are taken");
        use(context, player, new ItemStack(RuinWorks.EREGION_POTTERY_SHARD));
        context.assertTrue(world.getBlockState(context.getAbsolutePos(VESSEL)).isOf(DecorativeBlockRegistryME.DWARVEN_VASE),
            "another culture's shard does nothing");
        context.complete();
    }

    @GameTest
    public void aBrokenVesselKeepsItsCountWhenCarried(TestContext context) {
        ServerWorld world = context.getWorld();
        context.setBlockState(VESSEL.down(), Blocks.STONE.getDefaultState());
        BlockState held = RuinWorks.BROKEN_RATION_JAR.getDefaultState().with(BrokenVesselBlock.SHARDS, 4);
        context.setBlockState(VESSEL, held);
        BlockPos at = context.getAbsolutePos(VESSEL);
        List<ItemStack> drops = Block.getDroppedStacks(held, world, at, null);
        context.assertTrue(drops.size() == 1 && drops.getFirst().isOf(RuinWorks.BROKEN_RATION_JAR.asItem()), "it drops itself");
        ItemStack item = drops.getFirst();
        context.assertEquals(4, MendVesselRecipe.heldBy(item), "the item keeps the four shards");
        context.setBlockState(VESSEL, Blocks.AIR.getDefaultState());
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        player.setStackInHand(Hand.MAIN_HAND, item);
        BlockPos floor = at.down();
        item.useOnBlock(new ItemUsageContext(player, Hand.MAIN_HAND, new BlockHitResult(Vec3d.ofCenter(floor).add(0, 0.5, 0), Direction.UP, floor, false)));
        context.assertEquals(4, context.getBlockState(VESSEL).get(BrokenVesselBlock.SHARDS), "set down again, it still holds four");
        context.complete();
    }

    @GameTest
    public void theGridMendsWithoutLosingAShard(TestContext context) {
        ServerWorld world = context.getWorld();
        MendVesselRecipe recipe = new MendVesselRecipe(CraftingRecipeCategory.MISC);
        RuinVessel vase = RuinVessel.ofBroken(world.getRegistryManager(), RuinWorks.BROKEN_NOLDORIN_VASE).orElseThrow();
        ItemStack shard = new ItemStack(vase.shard());
        ItemStack fiveHeld = MendVesselRecipe.result(vase, 5);

        ItemStack seven = recipe.craft(grid(fiveHeld, shard, shard), world.getRegistryManager());
        context.assertEquals(7, MendVesselRecipe.heldBy(seven), "five held and two more make seven");
        ItemStack whole = recipe.craft(grid(fiveHeld, shard, shard, shard), world.getRegistryManager());
        context.assertTrue(whole.isOf(DecorativeBlockRegistryME.NOLDORIN_VASE.asItem()) && mended(whole), "three more make it whole, mended");
        context.assertFalse(recipe.matches(grid(fiveHeld, shard, shard, shard, shard), world), "a grid that passes the whole count doesn't match");
        context.assertFalse(recipe.matches(grid(fiveHeld, new ItemStack(RuinWorks.DWARVEN_POTTERY_SHARD)), world), "another culture's shard doesn't match");
        ItemStack started = recipe.craft(grid(shard, shard, shard), world.getRegistryManager());
        context.assertTrue(started.isOf(RuinWorks.BROKEN_NOLDORIN_VASE.asItem()) && MendVesselRecipe.heldBy(started) == 3, "loose shards start a pot");
        context.assertFalse(recipe.matches(grid(shard), world), "one shard alone starts nothing");
        context.complete();
    }

    @GameTest
    public void aRingOfDwarvenShardsMakesAMendedVase(TestContext context) {
        ServerWorld world = context.getWorld();
        ItemStack shard = new ItemStack(RuinWorks.DWARVEN_POTTERY_SHARD);
        List<ItemStack> ring = new ArrayList<>(Collections.nCopies(9, shard));
        ring.set(4, ItemStack.EMPTY);
        CraftingRecipeInput input = CraftingRecipeInput.create(3, 3, ring);
        ItemStack out = world.getRecipeManager().getFirstMatch(RecipeType.CRAFTING, input, world)
            .map(entry -> entry.value().craft(input, world.getRegistryManager())).orElse(ItemStack.EMPTY);
        context.assertTrue(out.isOf(DecorativeBlockRegistryME.DWARVEN_VASE.asItem()) && mended(out), "eight Dwarven shards make a mended vase");
        context.complete();
    }

    @GameTest
    public void onlyAMendedPotCracksIntoShards(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos at = context.getAbsolutePos(VESSEL);
        BlockState cracked = DecorativeBlockRegistryME.DWARVEN_VASE.getDefaultState().with(DecoratedPotBlock.CRACKED, true);
        List<ItemStack> crafted = Block.getDroppedStacks(cracked, world, at, null);
        context.assertTrue(crafted.stream().noneMatch(stack -> stack.isOf(RuinWorks.DWARVEN_POTTERY_SHARD)),
            "a crafted vase broken cracked gives no shards");
        context.assertTrue(crafted.stream().anyMatch(stack -> stack.isOf(DecorativeBlockRegistryME.DWARVEN_VASE.asItem())),
            "it drops the vase, as before");
        List<ItemStack> mended = Block.getDroppedStacks(cracked.with(MendedPotBlock.MENDED, true), world, at, null);
        context.assertTrue(mended.size() == 1 && mended.getFirst().isOf(RuinWorks.DWARVEN_POTTERY_SHARD) && mended.getFirst().getCount() == 4,
            "a mended vase broken cracked gives half its eight shards");
        context.complete();
    }

    @GameTest
    public void crouchingWithAShardStartsAPot(TestContext context) {
        ServerWorld world = context.getWorld();
        context.setBlockState(VESSEL.down(), Blocks.STONE.getDefaultState());
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        player.setSneaking(true);
        ItemStack shard = new ItemStack(RuinWorks.FEANOREAN_POTTERY_SHARD, 2);
        player.setStackInHand(Hand.MAIN_HAND, shard);
        BlockPos floor = context.getAbsolutePos(VESSEL.down());
        UseBlockCallback.EVENT.invoker().interact(player, world, Hand.MAIN_HAND,
            new BlockHitResult(Vec3d.ofCenter(floor).add(0, 0.5, 0), Direction.UP, floor, false));
        BlockState started = context.getBlockState(VESSEL);
        context.assertTrue(started.isOf(RuinWorks.BROKEN_RATION_JAR) && started.get(BrokenVesselBlock.SHARDS) == 1,
            "a Fëanorean shard starts a broken Ration Jar holding one");
        context.assertEquals(1, shard.getCount(), "the shard is used");
        context.complete();
    }

    private static void use(TestContext context, PlayerEntity player, ItemStack stack) {
        BlockPos at = context.getAbsolutePos(VESSEL);
        context.getBlockState(VESSEL).onUseWithItem(stack, context.getWorld(), player, Hand.MAIN_HAND,
            new BlockHitResult(Vec3d.ofCenter(at), Direction.UP, at, false));
    }

    private static boolean mended(ItemStack stack) {
        return Boolean.TRUE.equals(stack.getOrDefault(DataComponentTypes.BLOCK_STATE, BlockStateComponent.DEFAULT).getValue(MendedPotBlock.MENDED));
    }

    private static CraftingRecipeInput grid(ItemStack... stacks) {
        List<ItemStack> slots = new ArrayList<>();
        for (ItemStack stack : stacks) slots.add(stack.copyWithCount(1));
        while (slots.size() < 9) slots.add(ItemStack.EMPTY);
        return CraftingRecipeInput.create(3, 3, slots);
    }
}

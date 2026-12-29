package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Blocks;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.FoodComponent;
import net.minecraft.entity.player.HungerManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.test.TestContext;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.sevenstars.middleearth.features.cooking.CookingBlocks;
import net.sevenstars.middleearth.features.cooking.block.plate.PlateBlockEntity;

/** Eating a dish off a plate, with no meal laid, feeds exactly that dish: no more than eating it from the hand. */
public class PlateTests {
    private static final BlockPos PLATE = new BlockPos(1, 2, 1);
    private static final int START_FOOD = 4;

    @GameTest
    public void aPlatedDishFeedsItsOwnFood(TestContext context) {
        context.setBlockState(PLATE.down(), Blocks.STONE.getDefaultState());
        context.setBlockState(PLATE, CookingBlocks.CERAMIC_PLATE.getDefaultState());
        BlockPos at = context.getAbsolutePos(PLATE);
        ItemStack dish = new ItemStack(Items.COOKED_BEEF);
        FoodComponent food = dish.get(DataComponentTypes.FOOD);
        ((PlateBlockEntity) context.getWorld().getBlockEntity(at)).setStack(dish);

        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        HungerManager hunger = player.getHungerManager();
        hunger.setFoodLevel(START_FOOD);
        hunger.setSaturationLevel(0);
        context.getBlockState(PLATE).onUse(context.getWorld(), player, new BlockHitResult(Vec3d.ofCenter(at), Direction.UP, at, false));

        context.assertEquals(START_FOOD + food.nutrition(), hunger.getFoodLevel(), "the plate feeds the dish's nutrition, once");
        float saturation = Math.min(food.saturation(), hunger.getFoodLevel());
        context.assertTrue(Math.abs(hunger.getSaturationLevel() - saturation) < 1.0E-4F, "and its saturation, once");
        context.assertTrue(((PlateBlockEntity) context.getWorld().getBlockEntity(at)).getStack().isEmpty(), "the dish is eaten");
        context.complete();
    }
}

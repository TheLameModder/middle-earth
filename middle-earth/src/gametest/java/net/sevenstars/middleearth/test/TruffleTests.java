package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.test.TestContext;
import net.sevenstars.middleearth.features.cooking.herb.Herb;
import net.sevenstars.middleearth.features.cooking.herb.HerbItems;
import net.sevenstars.middleearth.features.cooking.herb.Seasoning;

/**
 * The truffle and truffle oil as seasonings: both season a dish more strongly than any herb and are kept on it, a
 * seasoned dish takes nothing more, and neither is eaten on its own.
 */
public class TruffleTests {
    @GameTest
    public void eachSeasoningAddsItsOwnBonus(TestContext context) {
        Item thyme = HerbItems.FRESH.get(Herb.THYME);
        context.assertEquals(Seasoning.FRESH_BONUS, Seasoning.bonus(thyme), "a fresh herb");
        context.assertEquals(Seasoning.DRIED_BONUS, Seasoning.bonus(HerbItems.DRIED.get(Herb.THYME)), "a dried herb");
        context.assertEquals(Seasoning.TRUFFLE_BONUS, Seasoning.bonus(HerbItems.TRUFFLE), "a truffle");
        context.assertEquals(Seasoning.TRUFFLE_BONUS, Seasoning.bonus(HerbItems.TRUFFLE_OIL), "truffle oil");
        context.assertEquals(0, Seasoning.bonus(Items.STICK), "a stick seasons nothing");
        context.assertTrue(Seasoning.isSeasoning(HerbItems.TRUFFLE.getDefaultStack())
            && Seasoning.isSeasoning(HerbItems.TRUFFLE_OIL.getDefaultStack())
            && Seasoning.isSeasoning(thyme.getDefaultStack()), "the herbs, the truffle and its oil all season");
        context.complete();
    }

    @GameTest
    public void aTruffleSeasonsADishOnce(TestContext context) {
        ItemStack stew = new ItemStack(Items.MUSHROOM_STEW);
        int before = stew.get(DataComponentTypes.FOOD).nutrition();
        Seasoning.season(stew, HerbItems.TRUFFLE);
        context.assertEquals(before + Seasoning.TRUFFLE_BONUS, stew.get(DataComponentTypes.FOOD).nutrition(), "the truffle adds its bonus");
        context.assertTrue(stew.get(Seasoning.SEASONED) == HerbItems.TRUFFLE, "the dish keeps the truffle");
        context.assertFalse(Seasoning.takes(stew, HerbItems.TRUFFLE_OIL), "a seasoned dish takes no second seasoning");
        context.complete();
    }

    @GameTest
    public void neitherIsEatenOnItsOwn(TestContext context) {
        context.assertFalse(HerbItems.TRUFFLE.getDefaultStack().contains(DataComponentTypes.FOOD), "the truffle is no food");
        context.assertFalse(HerbItems.TRUFFLE_OIL.getDefaultStack().contains(DataComponentTypes.FOOD), "nor is its oil");
        context.complete();
    }
}

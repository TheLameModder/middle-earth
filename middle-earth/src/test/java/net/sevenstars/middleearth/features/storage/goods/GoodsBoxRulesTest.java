package net.sevenstars.middleearth.features.storage.goods;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * The goods boxes' arithmetic for 64-, 16- and 1-stack goods: 54 or five stacks of capacity, a fill step that shows
 * from the first item and rounds up, so the top step comes with the last eighth or fifth, and a comparator reading 1
 * for one item and 15 when full.
 */
class GoodsBoxRulesTest {
    private static final int CRATE = 54, BASKET = 5, CRATE_STEPS = 8, BASKET_STEPS = 5;

    @Test
    void capacityIsTheBoxsStacksOfTheGoods() {
        assertEquals(3456, GoodsBoxRules.capacity(CRATE, 64));
        assertEquals(864, GoodsBoxRules.capacity(CRATE, 16));
        assertEquals(5, GoodsBoxRules.capacity(BASKET, 1));
    }

    @Test
    void stepsRoundUpFromTheFirstItem() {
        assertEquals(0, GoodsBoxRules.step(0, 3456, CRATE_STEPS));
        assertEquals(1, GoodsBoxRules.step(1, 3456, CRATE_STEPS));
        assertEquals(1, GoodsBoxRules.step(432, 3456, CRATE_STEPS));
        assertEquals(2, GoodsBoxRules.step(433, 3456, CRATE_STEPS));
        assertEquals(7, GoodsBoxRules.step(3024, 3456, CRATE_STEPS));
        assertEquals(8, GoodsBoxRules.step(3025, 3456, CRATE_STEPS));
        assertEquals(8, GoodsBoxRules.step(3456, 3456, CRATE_STEPS));
        assertEquals(5, GoodsBoxRules.step(160, 160 * BASKET / CRATE, BASKET_STEPS));
        assertEquals(3, GoodsBoxRules.step(3, 5, BASKET_STEPS));
    }

    @Test
    void theComparatorReadsOneForAnItemAndFifteenWhenFull() {
        assertEquals(0, GoodsBoxRules.comparator(0, 3456));
        assertEquals(1, GoodsBoxRules.comparator(1, 3456));
        assertEquals(8, GoodsBoxRules.comparator(1728, 3456));
        assertEquals(14, GoodsBoxRules.comparator(3455, 3456));
        assertEquals(15, GoodsBoxRules.comparator(3456, 3456));
        assertEquals(15, GoodsBoxRules.comparator(5, 5));
    }
}

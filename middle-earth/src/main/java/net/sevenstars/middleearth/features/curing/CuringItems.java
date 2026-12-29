package net.sevenstars.middleearth.features.curing;

import net.minecraft.item.Item;
import net.sevenstars.middleearth.features.dishes.DishIngredients;

/** The cured meats the rack makes beside the dried and smoked fish and Jerky; all are road food (see DishIngredients). */
public final class CuringItems {
    public static final Item SALT_PORK = DishIngredients.roadFood("salt_pork", 5, 6.0F);
    public static final Item SMOKED_PORK = DishIngredients.roadFood("smoked_pork", 6, 7.2F);
    public static final Item DRIED_POULTRY_LEG = DishIngredients.roadFood("dried_poultry_leg", 4, 4.8F);
    public static final Item POULTRY_JERKY = DishIngredients.roadFood("poultry_jerky", 2, 2.4F);
    public static final Item DRIED_CRAB_CLAW = DishIngredients.roadFood("dried_crab_claw", 4, 4.8F);

    private CuringItems() {
    }
}

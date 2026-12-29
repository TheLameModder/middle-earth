package net.sevenstars.middleearth.common.food;

import net.minecraft.item.ItemStack;

import java.util.List;

/** A block entity that holds food or drink on a table, read by systems that look at a whole table at once. */
public interface TablePlace {
    /** The dishes standing here; empty stacks are left out. */
    List<ItemStack> tableDishes();

    /** The drink vessels standing here, full or empty; empty slots are left out. */
    List<ItemStack> tableDrinks();

    /** Clears what was eaten here once a whole meal is finished: dishes go; empty bowls, vessels and non-food fare stay. */
    void clearTable();

    /** The stacks returned by {@link #tableDishes()} were changed in place; save and re-sync them without firing CHANGED. */
    void tableTouched();
}

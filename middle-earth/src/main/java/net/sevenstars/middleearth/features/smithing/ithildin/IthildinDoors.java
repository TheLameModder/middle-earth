package net.sevenstars.middleearth.features.smithing.ithildin;

import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.item.Item;
import net.sevenstars.middleearth.common.registration.BlockRegistrar;
import net.sevenstars.middleearth.common.registration.ItemRegistrar;
import net.sevenstars.middleearth.item.items.DoorBlockItem;
import net.sevenstars.middleearth.item.utils.ItemGroupsME;

/**
 * The ithildin doors: the Doors of Durin, which stand at the West-gate of Moria and are not crafted, and the hidden
 * ithildin door, a dwarven door players can make that matches an izheraban wall by day.
 */
public final class IthildinDoors {
    private static final int LIT_LIGHT = 7;

    public static final Block DOORS_OF_DURIN = door("doors_of_durin");
    public static final Block HIDDEN_ITHILDIN_DOOR = door("hidden_ithildin_door");

    public static final Item DOORS_OF_DURIN_ITEM = item("doors_of_durin", DOORS_OF_DURIN);
    public static final Item HIDDEN_ITHILDIN_DOOR_ITEM = item("hidden_ithildin_door", HIDDEN_ITHILDIN_DOOR);

    private IthildinDoors() {}

    private static Block door(String name) {
        return BlockRegistrar.register(name, IthildinDoorBlock::new, AbstractBlock.Settings.copy(Blocks.STONE)
            .nonOpaque().ticksRandomly().pistonBehavior(PistonBehavior.BLOCK)
            .luminance(state -> state.get(IthildinDoorBlock.LIT) ? LIT_LIGHT : 0));
    }

    private static Item item(String name, Block door) {
        return ItemRegistrar.register(name, settings -> new DoorBlockItem((IthildinDoorBlock) door, settings),
            new Item.Settings().maxCount(16), ItemGroupsME.DECORATIVES_BLOCKS_CONTENT);
    }
}

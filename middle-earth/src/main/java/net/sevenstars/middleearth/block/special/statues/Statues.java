package net.sevenstars.middleearth.block.special.statues;

import net.minecraft.block.Block;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.BlockStateComponent;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.text.Text;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.datageneration.content.TranslationEntries;
import net.sevenstars.middleearth.item.DecorativeItemsME;
import net.sevenstars.middleearth.item.utils.ItemGroupsME;

import java.util.List;

/**
 * The statues that can be chiselled and weathered, and their worn-down forms in the creative tab. Each statue is one
 * block; its cracked, ruined and broken forms are stacks of the same item carrying a block state and a name, listed
 * straight after the intact statue. Aged and mossy forms are made in the world with a brush or moss, and keep their
 * finish when mined.
 */
public final class Statues {
    /** Statues the chisel, moss, shears and brush work on. */
    public static final TagKey<Block> CHISELABLE = TagKey.of(RegistryKeys.BLOCK, MiddleEarth.id("chiselable_statues"));
    /** Every chisel, the same tag stone carving uses. */
    public static final TagKey<Item> CHISELS = TagKey.of(RegistryKeys.ITEM, MiddleEarth.id("chisels"));
    /** What grows moss on a statue. */
    public static final TagKey<Item> MOSS = TagKey.of(RegistryKeys.ITEM, MiddleEarth.id("statue_moss"));

    private static final List<StatueCondition> WORN = List.of(StatueCondition.CRACKED, StatueCondition.RUINED, StatueCondition.BROKEN);

    private static boolean listed;

    private Statues() {
    }

    private static List<Item> statues() {
        return List.of(DecorativeItemsME.BASALT_STATUE, DecorativeItemsME.CALCITE_STATUE, DecorativeItemsME.DEEPSLATE_STATUE,
                DecorativeItemsME.DIORITE_STATUE, DecorativeItemsME.GABBRO_STATUE, DecorativeItemsME.GALONN_STATUE,
                DecorativeItemsME.NOLDORIN_STATUE, DecorativeItemsME.KHAGALABAN_STATUE, DecorativeItemsME.PUMICE_STATUE,
                DecorativeItemsME.TUFF_STATUE, DecorativeItemsME.ZIGILABAN_STATUE);
    }

    /** "item.middle-earth.galonn_statue.ruined": the name a ruined galonn statue stack carries. */
    public static String nameKey(Item statue, StatueCondition condition) {
        return statue.getTranslationKey() + "." + condition.asString();
    }

    /** A statue stack that places in the given condition, named for it. */
    public static ItemStack stack(Item statue, StatueCondition condition) {
        ItemStack stack = new ItemStack(statue);
        if (condition == StatueCondition.INTACT) return stack;
        stack.set(DataComponentTypes.BLOCK_STATE, BlockStateComponent.DEFAULT.with(StatueBlock.CONDITION, condition));
        stack.set(DataComponentTypes.ITEM_NAME, Text.translatable(nameKey(statue, condition)));
        return stack;
    }

    /** Names the worn forms and lists them in the decorative tab after each intact statue. Runs once. */
    public static void register() {
        if (listed) return;
        listed = true;
        List<ItemStack> tab = ItemGroupsME.DECORATIVES_BLOCKS_CONTENT;
        for (Item statue : statues()) {
            String name = title(Registries.ITEM.getId(statue).getPath());
            int at = indexOf(tab, statue);
            for (StatueCondition condition : WORN) {
                TranslationEntries.manualEntries.put(nameKey(statue, condition), title(condition.asString()) + " " + name);
                if (at >= 0) tab.add(++at, stack(statue, condition));
            }
        }
    }

    private static int indexOf(List<ItemStack> tab, Item item) {
        for (int i = 0; i < tab.size(); i++) {
            if (tab.get(i).isOf(item) && !tab.get(i).contains(DataComponentTypes.BLOCK_STATE)) return i;
        }
        return -1;
    }

    /** "galonn_statue" becomes "Galonn Statue". */
    private static String title(String id) {
        StringBuilder out = new StringBuilder();
        for (String word : id.split("_")) {
            if (!out.isEmpty()) out.append(' ');
            out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return out.toString();
    }
}

package net.sevenstars.middleearth.features.storage.goods;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.Optional;

/**
 * Goods crates and baskets for other features, such as settlements stocking and drawing from their stores. Everything
 * goes through the box's own rules: one item with its default components only, up to the box's capacity, locked to
 * that item until the box is empty. Server thread only.
 */
public final class GoodsBoxes {
    /** One kind of goods and how many of it. */
    public record ItemCount(Item item, int count) {
    }

    private GoodsBoxes() {
    }

    /** What the box at pos holds; empty when it holds nothing or pos is no goods box. */
    public static Optional<ItemCount> contents(World world, BlockPos pos) {
        if (!(world.getBlockEntity(pos) instanceof GoodsBoxBlockEntity box) || box.isEmpty()) return Optional.empty();
        return Optional.of(new ItemCount(box.item(), box.count()));
    }

    /** Puts up to count of the template's item in, returning how many were taken; an empty box takes the item's type. */
    public static int insert(ServerWorld world, BlockPos pos, ItemStack template, int count) {
        return world.getBlockEntity(pos) instanceof GoodsBoxBlockEntity box ? box.insert(template, count) : 0;
    }

    /** How many of the stack the box at pos would take, changing nothing; 0 when pos is no goods box. */
    public static int roomFor(World world, BlockPos pos, ItemStack stack) {
        return world.getBlockEntity(pos) instanceof GoodsBoxBlockEntity box ? box.roomFor(stack) : 0;
    }

    public static boolean isGoodsBox(World world, BlockPos pos) {
        return world.getBlockEntity(pos) instanceof GoodsBoxBlockEntity;
    }

    /** Takes out up to count items, at most one stack a call; taking the last clears the box's lock. */
    public static ItemStack take(ServerWorld world, BlockPos pos, int count) {
        return world.getBlockEntity(pos) instanceof GoodsBoxBlockEntity box ? box.take(count) : ItemStack.EMPTY;
    }
}

package net.sevenstars.middleearth.features.storage.goods;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.DecoratedPotBlockEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.wheel.CrosshairHuds;
import net.sevenstars.middleearth.wheel.HudView;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The crosshair readout for blocks that hold one kind of goods: the item's icon over its name and count, or "Empty".
 * Goods crates and baskets are read from their own contents; pots from vanilla's decorated-pot block entity, which the
 * mod's jugs, jars, amphorae and vases share. The view is built on the server when the player's client asks about what
 * it looks at, so nothing extra is synced.
 */
public final class StoredGoodsHud {
    private static final String HUD = "hud." + MiddleEarth.MOD_ID + ".stored_goods.";

    private StoredGoodsHud() {
    }

    public static void register() {
        CrosshairHuds.registerSource(MiddleEarth.id("stored_goods"), (context, args) -> view(context.blockEntity()));
    }

    /** The readout for a block entity that stores goods, or null for any other and for a pot whose loot isn't rolled. */
    public static @Nullable HudView view(@Nullable BlockEntity blockEntity) {
        if (blockEntity instanceof GoodsBoxBlockEntity box) {
            return box.isEmpty() ? of(ItemStack.EMPTY, 0) : of(new ItemStack(box.item()), box.count());
        }
        if (blockEntity instanceof DecoratedPotBlockEntity pot) {
            // reading the stack would roll a ruin pot's loot, and "Empty" would be untrue before it is rolled
            if (pot.getLootTable() != null) return null;
            ItemStack stack = pot.getStack();
            return of(stack, stack.getCount());
        }
        return null;
    }

    /** One icon and "<name> ×<count>"; the count is text, since a box holds more than a stack's count can show. */
    public static HudView of(ItemStack stack, int count) {
        if (stack.isEmpty() || count <= 0) {
            return new HudView(List.of(), List.of(), null, Text.translatable(HUD + "empty"));
        }
        return new HudView(List.of(stack.copyWithCount(1)), List.of(), null,
            Text.translatable(HUD + "count", stack.getName(), count));
    }
}

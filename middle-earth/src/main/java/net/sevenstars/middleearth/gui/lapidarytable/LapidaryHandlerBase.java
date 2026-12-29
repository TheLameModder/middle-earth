package net.sevenstars.middleearth.gui.lapidarytable;

import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.ScreenHandlerContext;
import net.minecraft.screen.ScreenHandlerType;
import net.sevenstars.middleearth.block.special.lapidarytable.TableUser;
import org.jetbrains.annotations.Nullable;

/**
 * What both lapidary screens share: the slot row and inventory layout, and holding the table for the one player using
 * it until the screen closes.
 */
public abstract class LapidaryHandlerBase extends ScreenHandler implements TableUser.Screen {
    public static final int GEM_SLOT_Y = 22;
    public static final int INVENTORY_X = 44;
    public static final int INVENTORY_Y = 177;

    protected final ScreenHandlerContext context;
    protected final PlayerEntity player;
    private final @Nullable BlockEntity table;
    private final @Nullable TableUser users;
    private final Block block;

    protected LapidaryHandlerBase(@Nullable ScreenHandlerType<?> type, int syncId, PlayerEntity player,
                                  ScreenHandlerContext context, @Nullable BlockEntity table, @Nullable TableUser users,
                                  Block block) {
        super(type, syncId);
        this.context = context;
        this.player = player;
        this.table = table;
        this.users = users;
        this.block = block;
        if (users != null && !isClient()) {
            users.claim(player.getUuid());
        }
    }

    protected boolean isClient() {
        return player.getEntityWorld().isClient();
    }

    @Override
    public boolean isFor(BlockEntity table) {
        return this.table == table;
    }

    @Override
    public boolean canUse(PlayerEntity player) {
        return canUse(context, player, block);
    }

    @Override
    public void onClosed(PlayerEntity player) {
        super.onClosed(player);
        if (users != null) {
            users.release(player.getUuid());
        }
    }
}

package net.sevenstars.middleearth.block.special.lapidarytable;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * The one player working at a lapidary table. The claim lapses on its own once that player has left or closed the
 * table's screen, so a crash or disconnect never locks the table.
 */
public final class TableUser {
    /** A screen handler that can say which table it was opened on. */
    public interface Screen {
        boolean isFor(BlockEntity table);
    }

    private final BlockEntity table;
    private @Nullable UUID user;

    public TableUser(BlockEntity table) {
        this.table = table;
    }

    /** The player other than {@code player} who still has this table open, if any. */
    public @Nullable ServerPlayerEntity other(PlayerEntity player) {
        if (user == null || user.equals(player.getUuid()) || table.getWorld() == null || table.getWorld().getServer() == null) {
            return null;
        }
        ServerPlayerEntity holder = table.getWorld().getServer().getPlayerManager().getPlayer(user);
        if (holder == null || !(holder.currentScreenHandler instanceof Screen screen) || !screen.isFor(table)) {
            user = null;
            return null;
        }
        return holder;
    }

    public void claim(UUID player) {
        user = player;
    }

    public void release(UUID player) {
        if (player.equals(user)) {
            user = null;
        }
    }
}

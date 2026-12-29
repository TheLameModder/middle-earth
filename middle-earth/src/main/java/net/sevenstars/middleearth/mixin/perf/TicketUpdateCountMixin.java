package net.sevenstars.middleearth.mixin.perf;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.world.ChunkLevelManager;
import net.minecraft.server.world.ServerChunkLoadingManager;
import net.sevenstars.middleearth.perf.ServerCounters;
import org.spongepowered.asm.mixin.Mixin;

/** Counts and times the ticket-level update passes (see ServerCounters). */
@Mixin(ChunkLevelManager.class)
public abstract class TicketUpdateCountMixin {
    @WrapMethod(method = "update(Lnet/minecraft/server/world/ServerChunkLoadingManager;)Z")
    private boolean middleearth$countUpdate(ServerChunkLoadingManager manager, Operation<Boolean> original) {
        long start = System.nanoTime();
        boolean changed = original.call(manager);
        ServerCounters.ticketUpdate(System.nanoTime() - start, changed);
        return changed;
    }
}

package net.sevenstars.middleearth.mixin.perf;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.sevenstars.middleearth.perf.ServerCounters;
import org.spongepowered.asm.mixin.Mixin;

/** Counts and times each chunk task the server thread runs for its chunk manager (see ServerCounters). */
@Mixin(targets = "net.minecraft.server.world.ServerChunkManager$MainThreadExecutor")
public abstract class HandoffCountMixin {
    @WrapMethod(method = "executeTask(Ljava/lang/Runnable;)V")
    private void middleearth$countHandoff(Runnable task, Operation<Void> original) {
        long start = ServerCounters.handoffStart();
        try {
            original.call(task);
        } finally {
            ServerCounters.handoffEnd(start);
        }
    }
}

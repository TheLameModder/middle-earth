package net.sevenstars.middleearth.mixin.perf;

import net.minecraft.util.thread.ThreadExecutor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** How many task loops are running, read by StopDiagnostics. */
@Mixin(ThreadExecutor.class)
public interface ThreadExecutorAccessor {
    @Accessor("executionsInProgress")
    int middleearth$executionsInProgress();
}

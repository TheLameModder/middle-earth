package net.sevenstars.middleearth.mixin.perf;

import net.minecraft.util.thread.ReentrantThreadExecutor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** How many tasks are running, read by StopDiagnostics. */
@Mixin(ReentrantThreadExecutor.class)
public interface ReentrantThreadExecutorAccessor {
    @Accessor("runningTasks")
    int middleearth$runningTasks();
}

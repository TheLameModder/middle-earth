package net.sevenstars.middleearth.mixin.perf;

import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The task loop's deadline state, read by StopDiagnostics. */
@Mixin(MinecraftServer.class)
public interface MinecraftServerTickAccessor {
    @Accessor("hasJustExecutedTask")
    boolean middleearth$hasJustExecutedTask();

    @Accessor("tickEndTimeNanos")
    long middleearth$tickEndTimeNanos();

    @Accessor("tickStartTimeNanos")
    long middleearth$tickStartTimeNanos();
}

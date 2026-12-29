package net.sevenstars.middleearth.mixin.perf;

import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import net.minecraft.world.chunk.light.LevelPropagator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** A propagator's pending levels and current level, read by StopDiagnostics. */
@Mixin(LevelPropagator.class)
public interface LevelPropagatorAccessor {
    @Accessor("pendingUpdates")
    Long2ByteMap middleearth$getPendingUpdates();

    @Invoker("getLevel")
    int middleearth$getLevel(long id);
}

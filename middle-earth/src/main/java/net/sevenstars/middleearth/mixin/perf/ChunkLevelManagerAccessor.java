package net.sevenstars.middleearth.mixin.perf;

import net.minecraft.server.world.ChunkLevelManager;
import net.minecraft.server.world.SimulationDistanceLevelPropagator;
import net.minecraft.server.world.TicketDistanceLevelPropagator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The ticket and simulation propagators, read by StopDiagnostics. */
@Mixin(ChunkLevelManager.class)
public interface ChunkLevelManagerAccessor {
    @Accessor("ticketDistanceLevelPropagator")
    TicketDistanceLevelPropagator middleearth$getTicketPropagator();

    @Accessor("simulationDistanceLevelPropagator")
    SimulationDistanceLevelPropagator middleearth$getSimulationPropagator();
}

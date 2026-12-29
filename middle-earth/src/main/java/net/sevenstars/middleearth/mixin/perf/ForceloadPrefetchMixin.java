package net.sevenstars.middleearth.mixin.perf;

import net.minecraft.server.command.ForceLoadCommand;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.util.math.ColumnPos;
import net.sevenstars.middleearth.features.generation.dimension.DimensionRegistryME;
import net.sevenstars.middleearth.perf.ForceloadPrefetch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Vanilla /forceload add forces one chunk and then waits for it before forcing the next, so a batch generates one chunk
 * at a time however many lanes are free. In the Middle-earth dimension the whole area is asked for first (see
 * ForceloadPrefetch), and those requests are dropped once the command returns, when the forced tickets hold the chunks.
 * If the command fails they expire on their own.
 */
@Mixin(ForceLoadCommand.class)
public abstract class ForceloadPrefetchMixin {
    @Inject(method = "executeChange", at = @At("HEAD"))
    private static void middleearth$prefetch(ServerCommandSource source, ColumnPos from, ColumnPos to, boolean forceLoaded,
                                             CallbackInfoReturnable<Integer> cir) {
        ForceloadPrefetch.release();
        ServerWorld world = source.getWorld();
        if (!forceLoaded || world.getRegistryKey() != DimensionRegistryME.ME_WORLD_KEY) return;
        // vanilla refuses positions outside the world border range itself
        if (Math.min(from.x(), to.x()) < -30_000_000 || Math.min(from.z(), to.z()) < -30_000_000
                || Math.max(from.x(), to.x()) >= 30_000_000 || Math.max(from.z(), to.z()) >= 30_000_000) return;
        ForceloadPrefetch.ask(world,
                ChunkSectionPos.getSectionCoord(Math.min(from.x(), to.x())), ChunkSectionPos.getSectionCoord(Math.min(from.z(), to.z())),
                ChunkSectionPos.getSectionCoord(Math.max(from.x(), to.x())), ChunkSectionPos.getSectionCoord(Math.max(from.z(), to.z())));
    }

    @Inject(method = "executeChange", at = @At("RETURN"))
    private static void middleearth$released(ServerCommandSource source, ColumnPos from, ColumnPos to, boolean forceLoaded,
                                             CallbackInfoReturnable<Integer> cir) {
        ForceloadPrefetch.release();
    }
}

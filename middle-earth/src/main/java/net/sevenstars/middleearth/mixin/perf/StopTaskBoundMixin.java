package net.sevenstars.middleearth.mixin.perf;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerChunkManager;
import net.sevenstars.middleearth.perf.ServerStop;
import net.sevenstars.middleearth.perf.ShutdownTaskBound;
import net.sevenstars.middleearth.perf.StopDiagnostics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.BooleanSupplier;

/**
 * While the server stops: bounds each pass of its task loop (see ShutdownTaskBound), and counts which queue each task
 * came from (see StopDiagnostics). Outside a stop the loop's own test is passed on unchanged.
 */
@Mixin(MinecraftServer.class)
public abstract class StopTaskBoundMixin {
    @WrapOperation(method = "runTasksTillTickEnd", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/MinecraftServer;runTasks(Ljava/util/function/BooleanSupplier;)V"), require = 1)
    private void middleearth$boundWhileStopping(MinecraftServer server, BooleanSupplier done, Operation<Void> original) {
        original.call(server, ServerStop.stopping(server)
                ? ShutdownTaskBound.bounded(done, ShutdownTaskBound.BOUND_NANOS, () -> StopDiagnostics.describe(server)) : done);
    }

    @WrapOperation(method = "runOneTask", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/world/ServerChunkManager;executeQueuedTasks()Z"), require = 1)
    private boolean middleearth$noteChunkTask(ServerChunkManager manager, Operation<Boolean> original, @Share("chunk") LocalBooleanRef chunk) {
        boolean ran = original.call(manager);
        if (ran) chunk.set(true);
        return ran;
    }

    @ModifyReturnValue(method = "runOneTask", at = @At("RETURN"), require = 1)
    private boolean middleearth$countTask(boolean ran, @Share("chunk") LocalBooleanRef chunk) {
        if (ran && StopDiagnostics.on()) StopDiagnostics.task(chunk.get());
        return ran;
    }
}

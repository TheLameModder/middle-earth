package net.sevenstars.middleearth.mixin.perf;

import net.sevenstars.middleearth.perf.ChunkWait;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BooleanSupplier;

/**
 * Marks the server thread as parked while it waits for a chunk (see ChunkWait). Vanilla's blocking getChunk paths all
 * wait in this executor's runTasks, and so does Lithium's replacement getChunk, so the mark sits on the wait itself
 * rather than inside any one getChunk body.
 */
@Mixin(targets = "net.minecraft.server.world.ServerChunkManager$MainThreadExecutor")
public abstract class ChunkWaitMixin {
    @Inject(method = "runTasks(Ljava/util/function/BooleanSupplier;)V", at = @At("HEAD"), require = 0)
    private void middleearth$parked(BooleanSupplier stopCondition, CallbackInfo ci) {
        ChunkWait.enter();
    }

    @Inject(method = "runTasks(Ljava/util/function/BooleanSupplier;)V", at = @At("RETURN"), require = 0)
    private void middleearth$resumed(BooleanSupplier stopCondition, CallbackInfo ci) {
        ChunkWait.exit();
    }
}

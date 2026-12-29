package net.sevenstars.middleearth.mixin.perf;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.world.ServerChunkLoadingManager;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.SerializedChunk;
import net.sevenstars.middleearth.perf.SaveStageTimers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Times the copy a chunk save takes on the server thread (see SaveStageTimers). */
@Mixin(ServerChunkLoadingManager.class)
public abstract class SaveTimerChunkMixin {
    @WrapOperation(method = "save(Lnet/minecraft/world/chunk/Chunk;)Z", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/chunk/SerializedChunk;fromChunk(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/world/chunk/Chunk;)Lnet/minecraft/world/chunk/SerializedChunk;"),
            require = 1, allow = 1)
    private SerializedChunk middleearth$timeCopy(ServerWorld world, Chunk chunk, Operation<SerializedChunk> original) {
        long start = SaveStageTimers.start();
        try {
            return original.call(world, chunk);
        } finally {
            SaveStageTimers.end(SaveStageTimers.Stage.COPY, start);
        }
    }
}

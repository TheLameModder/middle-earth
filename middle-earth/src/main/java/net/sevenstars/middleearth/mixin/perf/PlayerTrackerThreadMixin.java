package net.sevenstars.middleearth.mixin.perf;

import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ChunkLevelManager;
import net.minecraft.util.math.ChunkSectionPos;
import net.sevenstars.middleearth.perf.ServerThreadCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Strict runs only: a player entering or leaving a chunk's distance tracking must be on the server thread (see ServerThreadCheck). */
@Mixin(ChunkLevelManager.class)
public abstract class PlayerTrackerThreadMixin {
    @Inject(method = "handleChunkEnter", at = @At("HEAD"), require = 1)
    private void middleearth$enterOnServerThread(ChunkSectionPos pos, ServerPlayerEntity player, CallbackInfo ci) {
        ServerThreadCheck.check("A player entering chunk tracking");
    }

    @Inject(method = "handleChunkLeave", at = @At("HEAD"), require = 1)
    private void middleearth$leaveOnServerThread(ChunkSectionPos pos, ServerPlayerEntity player, CallbackInfo ci) {
        ServerThreadCheck.check("A player leaving chunk tracking");
    }
}

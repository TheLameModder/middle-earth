package net.sevenstars.middleearth.mixin.perf;

import net.minecraft.server.MinecraftServer;
import net.sevenstars.middleearth.perf.playersave.PlayerSaves;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The player-save queue starts with the server's run, /save-all flush waits for the queued player files, and a stop
 * drains them before its own last saves (see PlayerSaves).
 */
@Mixin(MinecraftServer.class)
public abstract class PlayerSavesServerMixin {
    @Inject(method = "runServer", at = @At("HEAD"), require = 1)
    private void middleearth$startPlayerFiles(CallbackInfo ci) {
        PlayerSaves.start((MinecraftServer) (Object) this);
    }

    @Inject(method = "saveAll", at = @At("RETURN"), require = 1)
    private void middleearth$flushPlayerFiles(boolean suppressLogs, boolean flush, boolean force, CallbackInfoReturnable<Boolean> cir) {
        if (flush) PlayerSaves.flush((MinecraftServer) (Object) this);
    }

    @Inject(method = "shutdown", at = @At("HEAD"), require = 1)
    private void middleearth$drainPlayerFiles(CallbackInfo ci) {
        PlayerSaves.stop((MinecraftServer) (Object) this);
    }
}

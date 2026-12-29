package net.sevenstars.middleearth.mixin.perf;

import com.mojang.authlib.GameProfile;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.WorldSavePath;
import net.sevenstars.middleearth.perf.SaveStageTimers;
import net.sevenstars.middleearth.perf.playersave.PlayerSaves;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.file.Path;

/** Loading a player's stats first waits for that file's pending write (see PlayerSaves); a player's whole save is timed. */
@Mixin(PlayerManager.class)
public abstract class PlayerSavesManagerMixin {
    @Shadow @Final private MinecraftServer server;
    @Unique private long middleearth$saveStart;

    @Inject(method = "savePlayerData", at = @At("HEAD"))
    private void middleearth$startSaveTimer(ServerPlayerEntity player, CallbackInfo ci) {
        middleearth$saveStart = SaveStageTimers.start();
    }

    @Inject(method = "savePlayerData", at = @At("RETURN"))
    private void middleearth$endSaveTimer(ServerPlayerEntity player, CallbackInfo ci) {
        SaveStageTimers.end(SaveStageTimers.Stage.PLAYER_SAVE, middleearth$saveStart);
    }

    @Inject(method = "locateStatFilePath", at = @At("HEAD"), require = 1)
    private void middleearth$awaitStatsSave(GameProfile profile, CallbackInfoReturnable<Path> cir) {
        PlayerSaves.awaitWritten(server.getSavePath(WorldSavePath.STATS).resolve(profile.id() + ".json"));
    }
}

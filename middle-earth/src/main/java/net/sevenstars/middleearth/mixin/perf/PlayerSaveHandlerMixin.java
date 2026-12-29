package net.sevenstars.middleearth.mixin.perf;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.PlayerConfigEntry;
import net.minecraft.world.PlayerSaveHandler;
import net.sevenstars.middleearth.perf.playersave.PlayerFileWrites;
import net.sevenstars.middleearth.perf.playersave.PlayerSaves;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileAttribute;
import java.util.Optional;

/**
 * Player data saves run vanilla's method in full; only its three file steps (temp file, compressed write, backup and
 * replace) become one queued write of the NBT vanilla built (see PlayerSaves). Loading a player's data first waits
 * for that file's pending write.
 */
@Mixin(PlayerSaveHandler.class)
public abstract class PlayerSaveHandlerMixin {
    @Shadow @Final private File playerDataDir;

    @WrapOperation(method = "savePlayerData", at = @At(value = "INVOKE",
            target = "Ljava/nio/file/Files;createTempFile(Ljava/nio/file/Path;Ljava/lang/String;Ljava/lang/String;[Ljava/nio/file/attribute/FileAttribute;)Ljava/nio/file/Path;"), require = 1)
    private Path middleearth$noTempWhenQueued(Path dir, String prefix, String suffix, FileAttribute<?>[] attributes, Operation<Path> original,
                                              @Share("queued") LocalBooleanRef queued) {
        if (!PlayerSaves.queueing()) return original.call(dir, prefix, suffix, attributes);
        queued.set(true);
        // never created: the two steps below see that this save is queued and skip it
        return dir.resolve(prefix + "queued" + suffix);
    }

    @WrapOperation(method = "savePlayerData", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/nbt/NbtIo;writeCompressed(Lnet/minecraft/nbt/NbtCompound;Ljava/nio/file/Path;)V"), require = 1)
    private void middleearth$queueWrite(NbtCompound nbt, Path temp, Operation<Void> original, @Share("queued") LocalBooleanRef queued,
                                        @Local(argsOnly = true) PlayerEntity player) {
        if (!queued.get()) {
            original.call(nbt, temp);
            return;
        }
        PlayerSaves.submit(PlayerFileWrites.playerData(playerDataDir.toPath(), player.getUuidAsString(), player.getStringifiedName(), nbt));
    }

    @WrapOperation(method = "savePlayerData", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/Util;backupAndReplace(Ljava/nio/file/Path;Ljava/nio/file/Path;Ljava/nio/file/Path;)V"), require = 1)
    private void middleearth$noReplaceWhenQueued(Path current, Path temp, Path backup, Operation<Void> original, @Share("queued") LocalBooleanRef queued) {
        if (!queued.get()) original.call(current, temp, backup);
    }

    @Inject(method = "savePlayerData", at = @At("RETURN"), require = 1)
    private void middleearth$countBody(PlayerEntity player, CallbackInfo ci) {
        PlayerSaves.bodyRan(0);
    }

    @Inject(method = "loadPlayerData(Lnet/minecraft/server/PlayerConfigEntry;)Ljava/util/Optional;", at = @At("HEAD"), require = 1)
    private void middleearth$awaitSave(PlayerConfigEntry entry, CallbackInfoReturnable<Optional<NbtCompound>> cir) {
        PlayerSaves.awaitWritten(playerDataDir.toPath().resolve(entry.id() + ".dat"));
    }
}

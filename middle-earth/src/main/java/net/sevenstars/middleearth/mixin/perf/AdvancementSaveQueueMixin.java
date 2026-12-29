package net.sevenstars.middleearth.mixin.perf;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.advancement.PlayerAdvancementTracker;
import net.minecraft.server.ServerAdvancementLoader;
import net.sevenstars.middleearth.perf.playersave.PlayerFileWrites;
import net.sevenstars.middleearth.perf.playersave.PlayerSaves;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.BufferedWriter;
import java.nio.charset.Charset;
import java.nio.file.OpenOption;
import java.nio.file.Path;

/**
 * Advancement saves run vanilla's method in full; the folder creation and the file it writes become one queued write
 * of the JSON text vanilla produced (see PlayerSaves). Loading them (at login and on a data pack reload) first waits
 * for that file's pending write.
 */
@Mixin(PlayerAdvancementTracker.class)
public abstract class AdvancementSaveQueueMixin {
    @Shadow @Final private Path filePath;

    @WrapOperation(method = "save", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/path/PathUtil;createDirectories(Ljava/nio/file/Path;)V"), require = 1)
    private void middleearth$foldersOnTheWorker(Path dir, Operation<Void> original) {
        if (!PlayerSaves.queueing()) original.call(dir);
    }

    @WrapOperation(method = "save", at = @At(value = "INVOKE",
            target = "Ljava/nio/file/Files;newBufferedWriter(Ljava/nio/file/Path;Ljava/nio/charset/Charset;[Ljava/nio/file/OpenOption;)Ljava/io/BufferedWriter;"), require = 1)
    private BufferedWriter middleearth$queueText(Path path, Charset charset, OpenOption[] options, Operation<BufferedWriter> original) {
        if (!PlayerSaves.queueing()) return original.call(path, charset, options);
        return new BufferedWriter(PlayerFileWrites.queuedText(path, false));
    }

    @Inject(method = "save", at = @At("RETURN"), require = 1)
    private void middleearth$countBody(CallbackInfo ci) {
        PlayerSaves.bodyRan(2);
    }

    @Inject(method = "load", at = @At("HEAD"), require = 1)
    private void middleearth$awaitSave(ServerAdvancementLoader loader, CallbackInfo ci) {
        PlayerSaves.awaitWritten(filePath);
    }
}

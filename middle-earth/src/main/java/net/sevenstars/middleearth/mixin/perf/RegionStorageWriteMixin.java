package net.sevenstars.middleearth.mixin.perf;

import net.minecraft.SharedConstants;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.storage.RegionBasedStorage;
import net.minecraft.world.storage.RegionFile;
import net.minecraft.world.storage.StorageKey;
import net.sevenstars.middleearth.perf.PrecompressedChunks;
import net.sevenstars.middleearth.perf.SaveStageTimers;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.IOException;
import java.nio.ByteBuffer;

// writes chunks the saver threads already compressed (see PrecompressedChunks); anything else goes the vanilla way
@Mixin(RegionBasedStorage.class)
public abstract class RegionStorageWriteMixin {
    @Shadow protected abstract RegionFile getRegionFile(ChunkPos pos) throws IOException;
    @Shadow @Final private StorageKey storageKey;

    @Inject(method = "write", at = @At("HEAD"), cancellable = true)
    private void middleearth$writePrecompressed(ChunkPos pos, NbtCompound nbt, CallbackInfo ci) throws IOException {
        if (nbt == null || SharedConstants.DONT_SAVE_WORLD) return;
        byte[] bytes = PrecompressedChunks.take(nbt);
        RegionFile file = bytes == null ? null : getRegionFile(pos);
        if (file == null || ((RegionFileAccessor) file).middleearth$getCompressionFormat().getId() != bytes[4]) {
            if ("chunk".equals(storageKey.type())) SaveStageTimers.diskEncoded();
            return;
        }
        ((RegionFileAccessor) file).middleearth$writeChunk(pos, ByteBuffer.wrap(bytes));
        ci.cancel();
    }
}

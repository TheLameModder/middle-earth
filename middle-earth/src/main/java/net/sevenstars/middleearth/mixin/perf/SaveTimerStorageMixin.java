package net.sevenstars.middleearth.mixin.perf;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.storage.RegionBasedStorage;
import net.minecraft.world.storage.StorageKey;
import net.sevenstars.middleearth.perf.SaveStageTimers;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Times region-file writes, chunk data apart from entity and point-of-interest data, and ends a chunk's wait for the disk (see SaveStageTimers). */
@Mixin(RegionBasedStorage.class)
public abstract class SaveTimerStorageMixin {
    @Shadow @Final private StorageKey storageKey;

    @WrapMethod(method = "write")
    private void middleearth$timeWrite(ChunkPos pos, NbtCompound nbt, Operation<Void> original) {
        boolean chunks = "chunk".equals(storageKey.type());
        if (chunks) SaveStageTimers.diskWriteStarts(pos.toLong());
        long start = SaveStageTimers.start();
        try {
            original.call(pos, nbt);
        } finally {
            SaveStageTimers.end(chunks ? SaveStageTimers.Stage.WRITE : SaveStageTimers.Stage.WRITE_OTHER, start);
        }
    }
}

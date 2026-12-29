package net.sevenstars.middleearth.mixin.perf;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.storage.RegionFile;
import net.sevenstars.middleearth.perf.SaveStageTimers;
import org.spongepowered.asm.mixin.Mixin;

/** Times the explicit force of a region file to disk, run on a flushing save (see SaveStageTimers). */
@Mixin(RegionFile.class)
public abstract class SaveTimerRegionFileMixin {
    @WrapMethod(method = "sync")
    private void middleearth$timeForce(Operation<Void> original) {
        long start = SaveStageTimers.start();
        try {
            original.call();
        } finally {
            SaveStageTimers.end(SaveStageTimers.Stage.FORCE, start);
        }
    }
}

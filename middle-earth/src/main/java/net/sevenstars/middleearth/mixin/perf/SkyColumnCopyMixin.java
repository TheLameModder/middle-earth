package net.sevenstars.middleearth.mixin.perf;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.sevenstars.middleearth.perf.ShardedColumnMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Sky light's snapshot copy of its column map publishes only the regions that changed (see ShardedColumnMap). */
@Mixin(targets = "net.minecraft.world.chunk.light.SkyLightStorage$Data")
public abstract class SkyColumnCopyMixin {
    @WrapOperation(method = "copy()Lnet/minecraft/world/chunk/light/SkyLightStorage$Data;", at = @At(value = "INVOKE",
            target = "Lit/unimi/dsi/fastutil/longs/Long2IntOpenHashMap;clone()Lit/unimi/dsi/fastutil/longs/Long2IntOpenHashMap;"), require = 1, allow = 1)
    private Long2IntOpenHashMap middleearth$publishColumns(Long2IntOpenHashMap live, Operation<Long2IntOpenHashMap> original) {
        return live instanceof ShardedColumnMap sharded ? sharded.publish() : original.call(live);
    }
}

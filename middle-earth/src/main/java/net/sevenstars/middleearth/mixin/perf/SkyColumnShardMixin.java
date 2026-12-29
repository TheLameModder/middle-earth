package net.sevenstars.middleearth.mixin.perf;

import net.minecraft.world.chunk.light.SkyLightStorage;
import net.sevenstars.middleearth.perf.ShardedColumnMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A new sky light storage gets a sharded column map (see ShardedColumnMap). */
@Mixin(SkyLightStorage.class)
public abstract class SkyColumnShardMixin {
    @Inject(method = "<init>", at = @At("TAIL"), require = 1)
    private void middleearth$shardColumns(CallbackInfo ci) {
        ShardedColumnMap.install(((LightStorageAccessor) this).middleearth$storage());
    }
}

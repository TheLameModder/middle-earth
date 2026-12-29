package net.sevenstars.middleearth.mixin.perf;

import net.minecraft.world.chunk.ChunkProvider;
import net.minecraft.world.chunk.ChunkToNibbleArrayMap;
import net.minecraft.world.chunk.light.LightStorage;
import net.sevenstars.middleearth.perf.ShardedNibbleMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A new light storage gets a sharded section map, sized by its world's height (see ShardedNibbleMap). */
@Mixin(LightStorage.class)
public abstract class LightStorageShardMixin {
    @Shadow @Final protected ChunkToNibbleArrayMap<?> storage;
    @Shadow @Final protected ChunkProvider chunkProvider;

    @Inject(method = "<init>", at = @At("TAIL"), require = 1)
    private void middleearth$shardSections(CallbackInfo ci) {
        ShardedNibbleMap.install(storage, chunkProvider);
    }
}

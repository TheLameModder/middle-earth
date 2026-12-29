package net.sevenstars.middleearth.mixin.perf;

import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import net.minecraft.world.chunk.light.LevelPropagator;
import net.sevenstars.middleearth.perf.ChunkDistanceLimit;
import net.sevenstars.middleearth.perf.ShutdownWatchdog;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A capped player-distance tracker (see NearbyChunkTicketUpdaterMixin) keeps no distance past its limit, as vanilla's
 * spawning tracker keeps none past its own range: a kept distance whose spread was stopped could fall behind its
 * neighbours, and a player leaving would then never reach it.
 */
@Mixin(targets = "net.minecraft.server.world.ChunkLevelManager$DistanceFromNearestPlayerTracker")
public abstract class DistanceFromNearestPlayerTrackerMixin implements ChunkDistanceLimit.Distances {
    @Shadow @Final protected Long2ByteMap distanceFromNearestPlayer;
    @Shadow @Final protected int maxDistance;

    @Shadow
    protected abstract void setLevel(long pos, int level);

    // known to the shutdown watchdog, which reports its size if a stop runs long
    @Inject(method = "<init>", at = @At("TAIL"), require = 1)
    private void middleearth$watch(CallbackInfo ci) {
        ShutdownWatchdog.tracked((LevelPropagator) (Object) this);
    }

    // past the limit counts as past the range: vanilla's own setLevel then drops the entry
    @ModifyVariable(method = "setLevel", at = @At("HEAD"), argsOnly = true, require = 1)
    private int middleearth$dropPastLimit(int level) {
        return (Object) this instanceof ChunkDistanceLimit limited && level > limited.middleearth$limit() ? maxDistance + 1 : level;
    }

    @Override
    public Long2ByteMap middleearth$distances() {
        return distanceFromNearestPlayer;
    }

    @Override
    public void middleearth$forget(long pos) {
        setLevel(pos, maxDistance + 1);
    }
}

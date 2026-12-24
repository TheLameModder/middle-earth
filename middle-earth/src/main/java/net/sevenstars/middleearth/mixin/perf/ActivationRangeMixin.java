package net.sevenstars.middleearth.mixin.perf;

import net.minecraft.entity.Entity;
import net.minecraft.server.world.ServerWorld;
import net.sevenstars.middleearth.perf.ActivationRange;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Idle mobs far from players skip most ticks (see ActivationRange). A skipped tick leaves the mob untouched, age
 * included: age then counts only the ticks the mob runs, so every "age % n" and "(age + id) % n" check in its goals
 * and its own code comes round in the same order as vanilla, only more slowly.
 */
@Mixin(ServerWorld.class)
public abstract class ActivationRangeMixin {
    @Inject(method = "tickEntity", at = @At("HEAD"), cancellable = true)
    private void middleearth$skipIdleFar(Entity entity, CallbackInfo ci) {
        if (ActivationRange.ENABLED && ActivationRange.skip((ServerWorld) (Object) this, entity)) {
            ci.cancel();
        }
    }
}

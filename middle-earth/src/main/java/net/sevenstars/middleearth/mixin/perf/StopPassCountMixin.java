package net.sevenstars.middleearth.mixin.perf;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.world.ServerChunkLoadingManager;
import net.minecraft.server.world.ServerChunkManager;
import net.sevenstars.middleearth.perf.StopDiagnostics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** While the server stops, counts each chunk pass, what it changed and the loaders it schedules (see StopDiagnostics). */
@Mixin(ServerChunkManager.class)
public abstract class StopPassCountMixin {
    @ModifyReturnValue(method = "updateChunks", at = @At("RETURN"), require = 1)
    private boolean middleearth$countPass(boolean changed) {
        if (StopDiagnostics.on()) StopDiagnostics.pass(changed);
        return changed;
    }

    @WrapOperation(method = "updateChunks", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/world/ServerChunkLoadingManager;updateHolderMap()Z"), require = 1)
    private boolean middleearth$countHolderMap(ServerChunkLoadingManager manager, Operation<Boolean> original) {
        boolean changed = original.call(manager);
        if (StopDiagnostics.on()) StopDiagnostics.holderMap(changed);
        return changed;
    }

    @WrapOperation(method = "updateChunks", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/world/ServerChunkLoadingManager;updateChunks()V"), require = 1)
    private void middleearth$countLoaders(ServerChunkLoadingManager manager, Operation<Void> original) {
        if (StopDiagnostics.on()) StopDiagnostics.loaders(((ServerChunkLoadingManagerAccessor) manager).middleearth$getLoaders().size());
        original.call(manager);
    }
}

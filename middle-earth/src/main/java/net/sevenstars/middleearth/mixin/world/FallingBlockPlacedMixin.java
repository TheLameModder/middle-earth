package net.sevenstars.middleearth.mixin.world;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.block.BlockState;
import net.minecraft.entity.FallingBlockEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.sevenstars.middleearth.features.world.placed.PlacedBlocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A player-placed block that falls (sand, gravel, anvils) keeps its flag where it lands. */
@Mixin(FallingBlockEntity.class)
public class FallingBlockPlacedMixin {
    @Inject(method = "spawnFromBlock", at = @At("RETURN"))
    private static void me$fall(World world, BlockPos pos, BlockState state, CallbackInfoReturnable<FallingBlockEntity> cir) {
        PlacedBlocks.onFall(world, pos, cir.getReturnValue());
    }

    // The only block set in tick is the landing
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;setBlockState(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;I)Z"))
    private boolean me$land(World world, BlockPos pos, BlockState state, int flags, Operation<Boolean> original) {
        boolean placed = original.call(world, pos, state, flags);
        if (placed) PlacedBlocks.onLanded(world, pos, (FallingBlockEntity) (Object) this);
        return placed;
    }
}

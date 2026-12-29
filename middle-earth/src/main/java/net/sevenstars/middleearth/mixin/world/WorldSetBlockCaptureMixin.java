package net.sevenstars.middleearth.mixin.world;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.sevenstars.middleearth.features.world.placed.PlacedCommands;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * While /place feature, jigsaw or structure runs, collects the positions it sets. Outside one this is a single static
 * read per block set, with no allocation: ModifyReturnValue makes no callback object.
 */
@Mixin(World.class)
public class WorldSetBlockCaptureMixin {
    @ModifyReturnValue(method = "setBlockState(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;II)Z", at = @At("RETURN"))
    private boolean me$capture(boolean placed, @Local(argsOnly = true) BlockPos pos) {
        if (placed && PlacedCommands.capturing()) PlacedCommands.onWorldSet((World) (Object) this, pos);
        return placed;
    }
}

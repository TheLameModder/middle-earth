package net.sevenstars.middleearth.mixin.world;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.block.PistonBlock;
import net.minecraft.block.piston.PistonHandler;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import net.sevenstars.middleearth.features.world.placed.PlacedBlocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Player- and settlement-placed flags travel with the blocks a piston pushes or pulls, and leave with those it breaks. */
@Mixin(PistonBlock.class)
public class PistonPlacedMixin {
    // move() asks for the broken blocks once, after the push is worked out and before anything moves
    @Inject(method = "move", at = @At(value = "INVOKE", target = "Lnet/minecraft/block/piston/PistonHandler;getBrokenBlocks()Ljava/util/List;", ordinal = 0))
    private void me$movePlaced(World world, BlockPos pos, Direction dir, boolean extend, CallbackInfoReturnable<Boolean> cir, @Local PistonHandler handler) {
        if (!world.isClient()) PlacedBlocks.onPistonMove(world, handler.getMovedBlocks(), handler.getBrokenBlocks(), extend ? dir : dir.getOpposite());
    }
}

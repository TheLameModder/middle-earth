package net.sevenstars.middleearth.mixin.client;

import net.minecraft.block.BlockState;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockView;
import net.sevenstars.middleearth.features.water.client.WaterMeshing;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Water surfaces carry the depth under them (WaterMeshing): a block turning to or from water below a surface in another
// section re-meshes that surface and its neighbouring columns, which share its corners
@Mixin(WorldRenderer.class)
public abstract class WaterDepthUpdateMixin {
    @Shadow
    public abstract void scheduleBlockRenders(int minX, int minY, int minZ, int maxX, int maxY, int maxZ);

    @Inject(method = "updateBlock", at = @At("TAIL"), require = 1)
    private void middleearth$rebuildWaterSurface(BlockView world, BlockPos pos, BlockState oldState, BlockState newState, int flags, CallbackInfo ci) {
        int surface = WaterMeshing.dirtySurface(world, pos, oldState.getFluidState().isIn(FluidTags.WATER), newState.getFluidState().isIn(FluidTags.WATER));
        if (surface != WaterMeshing.NO_SURFACE) scheduleBlockRenders(pos.getX() - 1, surface, pos.getZ() - 1, pos.getX() + 1, surface, pos.getZ() + 1);
    }
}

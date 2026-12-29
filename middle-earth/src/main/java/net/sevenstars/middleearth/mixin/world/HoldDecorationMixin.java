package net.sevenstars.middleearth.mixin.world;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.chunk.ChunkGenerator;
import net.minecraft.world.gen.feature.ConfiguredFeature;
import net.sevenstars.middleearth.features.generation.chunkgen.HoldDecorationGuard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keeps cave decoration out of the holds and deeps (see HoldDecorationGuard). */
@Mixin(ConfiguredFeature.class)
public class HoldDecorationMixin {
    @Inject(method = "generate", at = @At("HEAD"), cancellable = true)
    private void me$noCaveGrowthInHolds(StructureWorldAccess world, ChunkGenerator generator, Random random, BlockPos origin, CallbackInfoReturnable<Boolean> cir) {
        if (HoldDecorationGuard.skip(world, origin)) cir.setReturnValue(false);
    }
}

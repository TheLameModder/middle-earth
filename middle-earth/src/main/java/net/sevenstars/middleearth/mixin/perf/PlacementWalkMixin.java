package net.sevenstars.middleearth.mixin.perf;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.gen.feature.FeaturePlacementContext;
import net.minecraft.world.gen.feature.PlacedFeature;
import net.sevenstars.middleearth.perf.PlacementWalk;
import org.spongepowered.asm.mixin.Mixin;

/** Placed features walk their modifiers without vanilla's stream pipeline; same positions, same random draws. */
@Mixin(PlacedFeature.class)
public abstract class PlacementWalkMixin {
    @WrapMethod(method = "generate(Lnet/minecraft/world/gen/feature/FeaturePlacementContext;Lnet/minecraft/util/math/random/Random;Lnet/minecraft/util/math/BlockPos;)Z", require = 1)
    private boolean middleearth$walk(FeaturePlacementContext context, Random random, BlockPos pos, Operation<Boolean> original) {
        return PlacementWalk.generate((PlacedFeature) (Object) this, context, random, pos, PlacementWalk.FEATURE);
    }
}

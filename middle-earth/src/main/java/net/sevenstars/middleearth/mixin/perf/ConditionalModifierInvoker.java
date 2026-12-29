package net.sevenstars.middleearth.mixin.perf;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.gen.feature.FeaturePlacementContext;
import net.minecraft.world.gen.placementmodifier.AbstractConditionalPlacementModifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Read by PlacementWalk, which places features without streams. */
@Mixin(AbstractConditionalPlacementModifier.class)
public interface ConditionalModifierInvoker {
    @Invoker("shouldPlace")
    boolean middleearth$shouldPlace(FeaturePlacementContext context, Random random, BlockPos pos);
}

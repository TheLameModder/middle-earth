package net.sevenstars.middleearth.mixin.perf;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.gen.placementmodifier.AbstractCountPlacementModifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Read by PlacementWalk, which places features without streams. */
@Mixin(AbstractCountPlacementModifier.class)
public interface CountModifierInvoker {
    @Invoker("getCount")
    int middleearth$getCount(Random random, BlockPos pos);
}

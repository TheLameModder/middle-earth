package net.sevenstars.middleearth.mixin.perf;

import net.minecraft.util.math.intprovider.IntProvider;
import net.minecraft.world.gen.placementmodifier.RandomOffsetPlacementModifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Read by PlacementWalk, which places features without streams. */
@Mixin(RandomOffsetPlacementModifier.class)
public interface RandomOffsetModifierAccessor {
    @Accessor("spreadXz")
    IntProvider middleearth$spreadXz();

    @Accessor("spreadY")
    IntProvider middleearth$spreadY();
}

package net.sevenstars.middleearth.mixin.perf;

import net.minecraft.world.gen.heightprovider.HeightProvider;
import net.minecraft.world.gen.placementmodifier.HeightRangePlacementModifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Read by PlacementWalk, which places features without streams. */
@Mixin(HeightRangePlacementModifier.class)
public interface HeightRangeModifierAccessor {
    @Accessor("height")
    HeightProvider middleearth$height();
}

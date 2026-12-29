package net.sevenstars.middleearth.mixin.perf;

import net.minecraft.world.Heightmap;
import net.minecraft.world.gen.placementmodifier.HeightmapPlacementModifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Read by PlacementWalk, which places features without streams. */
@Mixin(HeightmapPlacementModifier.class)
public interface HeightmapModifierAccessor {
    @Accessor("heightmap")
    Heightmap.Type middleearth$heightmap();
}

package net.sevenstars.middleearth.mixin.perf;

import it.unimi.dsi.fastutil.shorts.Short2ObjectMap;
import net.minecraft.world.poi.PointOfInterest;
import net.minecraft.world.poi.PointOfInterestSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PointOfInterestSet.class)
public interface PointOfInterestSetAccessor {
    @Accessor("pointsOfInterestByPos")
    Short2ObjectMap<PointOfInterest> middleearth$points();
}

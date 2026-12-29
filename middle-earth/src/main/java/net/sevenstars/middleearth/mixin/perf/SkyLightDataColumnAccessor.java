package net.sevenstars.middleearth.mixin.perf;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.world.chunk.light.SkyLightStorage$Data")
public interface SkyLightDataColumnAccessor {
    @Accessor("columnToTopSection")
    Long2IntOpenHashMap middleearth$columns();

    @Mutable
    @Accessor("columnToTopSection")
    void middleearth$setColumns(Long2IntOpenHashMap columns);
}

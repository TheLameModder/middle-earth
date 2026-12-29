package net.sevenstars.middleearth.mixin.perf;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.world.chunk.ChunkNibbleArray;
import net.minecraft.world.chunk.ChunkToNibbleArrayMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** A light storage's section map, so a new storage's empty map can be swapped for a sharded one (see ShardedNibbleMap). */
@Mixin(ChunkToNibbleArrayMap.class)
public interface ChunkToNibbleArrayMapAccessor {
    @Accessor("arrays")
    Long2ObjectOpenHashMap<ChunkNibbleArray> middleearth$getArrays();

    @Mutable
    @Accessor("arrays")
    void middleearth$setArrays(Long2ObjectOpenHashMap<ChunkNibbleArray> arrays);
}

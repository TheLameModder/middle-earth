package net.sevenstars.middleearth.perf;

import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.ReadableContainer;

import java.util.Set;
import java.util.function.Consumer;

/**
 * Feature placement first gathers every biome in the chunks around the one it decorates: vanilla streams the chunks
 * and, per section, builds an index set and a method reference. Vanilla's own stream still picks the chunks (so any
 * radius another hook sets is kept); per chunk this walks each section's values in the same first-seen order, so the
 * set holds the same biomes in the same order. One walker per thread is reused, so nothing is allocated; a walk
 * started inside another on the same thread gets a walker of its own.
 */
public final class FeatureBiomeWalk implements Consumer<ChunkPos> {
    private static final ThreadLocal<FeatureBiomeWalk> WALKERS = ThreadLocal.withInitial(FeatureBiomeWalk::new);

    private StructureWorldAccess world;
    private Set<Object> biomes;
    private final Consumer<Object> add = value -> biomes.add(value);

    private FeatureBiomeWalk() {
    }

    /** A walker adding to biomes from world's chunks; pass it to the chunk stream, then to release, in a finally. */
    public static FeatureBiomeWalk start(StructureWorldAccess world, Set<Object> biomes) {
        FeatureBiomeWalk walker = WALKERS.get();
        if (walker.biomes != null) walker = new FeatureBiomeWalk();
        walker.world = world;
        walker.biomes = biomes;
        return walker;
    }

    public static void release(FeatureBiomeWalk walker) {
        walker.world = null;
        walker.biomes = null;
    }

    @Override
    public void accept(ChunkPos pos) {
        for (ChunkSection section : world.getChunk(pos.x, pos.z).getSectionArray()) {
            ReadableContainer<?> container = section.getBiomeContainer();
            if (container instanceof DistinctValues distinct) distinct.middleearth$forEachDistinct(add);
            else container.forEachValue(add::accept);
        }
    }
}

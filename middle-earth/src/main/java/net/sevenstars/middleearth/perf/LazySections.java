package net.sevenstars.middleearth.perf;

import net.minecraft.world.chunk.Chunk;

/**
 * Fresh proto-chunks get their sections on first read instead of at construction. Most early protos (structure
 * starts, structure references) never have a block written before they unload, yet vanilla gives each a full column
 * of empty sections: an air block container and a default biome container per section, about 9 KB a chunk. The
 * column is filled with exactly vanilla's empty sections the first time anything reads the array (getSectionArray or
 * getBiomeForNoiseGen, the only readers of the field), so what is read, generated and saved doesn't change.
 * Only a plain ProtoChunk built without a section array is lazy: protos loaded from disk, wrappers and full chunks
 * never are. The fill runs once under the chunk's lock and is published through a volatile field, so a worker thread
 * that sees the chunk filled sees every section complete. Off with lazyProtoSections=false in the perf settings.
 */
public final class LazySections {
    public static final boolean ENABLED = PerfSettings.flag("lazyProtoSections", true);

    private LazySections() {
    }

    /** Added to Chunk. */
    public interface Lazy {
        boolean middleearth$sectionsPending();
    }

    /** True while the chunk's sections haven't been read yet, so counting them would fill them. */
    public static boolean pending(Chunk chunk) {
        return ((Lazy) chunk).middleearth$sectionsPending();
    }
}

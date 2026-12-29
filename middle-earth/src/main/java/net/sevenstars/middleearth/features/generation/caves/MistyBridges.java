package net.sevenstars.middleearth.features.generation.caves;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * The bridges a Misty dwarf mine throws over its chasms, read from its structure JSON. Up to maxContinuations bridges, with
 * waveBridges openings over a drop tried each growth wave. From an opening, up to maxLead blocks of floor are walked to the
 * chasm's edge; the gap beyond must be from minGap to under maxGap blocks, with at least dropShare of it falling dropDepth
 * blocks or more. A span may end spanShortBy short of the far rim or reach spanLongBy into the rock. Behind the far landing
 * the mine goes on, assembled to continuationSize and kept with at least continuationMinPieces.
 */
public record MistyBridges(int maxContinuations, int waveBridges, int continuationSize, int continuationMinPieces, int maxLead, int minGap, int maxGap,
                           int dropDepth, float dropShare, int spanShortBy, int spanLongBy, int salt, int continuationSalt) {
    public static final Codec<MistyBridges> CODEC = RecordCodecBuilder.<MistyBridges>create(instance -> instance.group(
            Codec.intRange(0, 64).fieldOf("max_continuations").forGetter(MistyBridges::maxContinuations),
            Codec.intRange(0, 64).fieldOf("wave_bridges").forGetter(MistyBridges::waveBridges),
            Codec.intRange(0, 20).fieldOf("continuation_size").forGetter(MistyBridges::continuationSize),
            Codec.intRange(1, 1024).fieldOf("continuation_min_pieces").forGetter(MistyBridges::continuationMinPieces),
            Codec.intRange(0, 128).fieldOf("max_lead").forGetter(MistyBridges::maxLead),
            Codec.intRange(1, 128).fieldOf("min_gap").forGetter(MistyBridges::minGap),
            Codec.intRange(1, 128).fieldOf("max_gap").forGetter(MistyBridges::maxGap),
            Codec.intRange(1, 64).fieldOf("drop_depth").forGetter(MistyBridges::dropDepth),
            Codec.floatRange(0, 1).fieldOf("drop_share").forGetter(MistyBridges::dropShare),
            Codec.intRange(0, 16).fieldOf("span_short_by").forGetter(MistyBridges::spanShortBy),
            Codec.intRange(0, 16).fieldOf("span_long_by").forGetter(MistyBridges::spanLongBy),
            Codec.INT.fieldOf("salt").forGetter(MistyBridges::salt),
            Codec.INT.fieldOf("continuation_salt").forGetter(MistyBridges::continuationSalt)
    ).apply(instance, MistyBridges::new)).validate(MistyBridges::check);

    private static DataResult<MistyBridges> check(MistyBridges bridges) {
        return bridges.maxGap > bridges.minGap ? DataResult.success(bridges) : DataResult.error(() -> "max_gap not above min_gap: " + bridges);
    }
}

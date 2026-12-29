package net.sevenstars.middleearth.features.generation.caves;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Where a Misty dwarf mine may start and how big it grows, read from its structure JSON. A start chunk needs at least
 * minWeight of Misty cave around it, then wins a roll of placementRoll: peaksChance under the great peaks, elsewhereChance
 * anywhere else. The depth band is rolled out of bandRoll, and delvedDeep in bandRoll starts are delved deep. Up to tries start heights are
 * tried, each refused when more than maxAir of the block around it is open; the box is airRadius out and airHeight up.
 * The first assembly needs minPieces, and growth goes on to a target drawn from targetMin to targetMax.
 */
public record MistyStart(float minWeight, int placementRoll, int peaksChance, int elsewhereChance, int bandRoll, int delvedDeep, int tries,
                         float maxAir, int airRadius, int airHeight, int minPieces, int targetMin, int targetMax, int salt) {
    public static final Codec<MistyStart> CODEC = RecordCodecBuilder.<MistyStart>create(instance -> instance.group(
            Codec.floatRange(0, 1).fieldOf("min_weight").forGetter(MistyStart::minWeight),
            Codec.intRange(1, 65536).fieldOf("placement_roll").forGetter(MistyStart::placementRoll),
            Codec.intRange(0, 65536).fieldOf("peaks_chance").forGetter(MistyStart::peaksChance),
            Codec.intRange(0, 65536).fieldOf("elsewhere_chance").forGetter(MistyStart::elsewhereChance),
            Codec.intRange(1, 256).fieldOf("band_roll").forGetter(MistyStart::bandRoll),
            Codec.intRange(0, 256).fieldOf("delved_deep").forGetter(MistyStart::delvedDeep),
            Codec.intRange(1, 64).fieldOf("tries").forGetter(MistyStart::tries),
            Codec.floatRange(0, 1).fieldOf("max_air").forGetter(MistyStart::maxAir),
            Codec.intRange(0, 8).fieldOf("air_radius").forGetter(MistyStart::airRadius),
            Codec.intRange(0, 8).fieldOf("air_height").forGetter(MistyStart::airHeight),
            Codec.intRange(1, 1024).fieldOf("min_pieces").forGetter(MistyStart::minPieces),
            Codec.intRange(1, 1024).fieldOf("target_min").forGetter(MistyStart::targetMin),
            Codec.intRange(1, 1024).fieldOf("target_max").forGetter(MistyStart::targetMax),
            Codec.INT.fieldOf("salt").forGetter(MistyStart::salt)
    ).apply(instance, MistyStart::new)).validate(MistyStart::check);

    private static DataResult<MistyStart> check(MistyStart start) {
        if (start.targetMax < start.targetMin) return DataResult.error(() -> "target_max below target_min: " + start);
        if (start.peaksChance > start.placementRoll || start.elsewhereChance > start.placementRoll) return DataResult.error(() -> "a chance above placement_roll: " + start);
        if (start.delvedDeep > start.bandRoll) return DataResult.error(() -> "delved_deep above band_roll: " + start);
        return DataResult.success(start);
    }
}

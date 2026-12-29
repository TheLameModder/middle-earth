package net.sevenstars.middleearth.features.generation.ruins;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.generation.chunkgen.MiddleEarthChunkGenerator;
import net.sevenstars.middleearth.features.generation.chunkgen.map.MiddleEarthHeightMap;

/**
 * A raised mound for a fortress, set from the structure's JSON. Inside the inner ring the ground levels at the court
 * floor and between the rings a terrace lower; outside, it falls back to the island's own ground along a smoothstep,
 * measured from an octagon that rounds into a circle as it goes out. The fall is per_block times the height it makes
 * up, clamped to min..max, with a ragged foot, and gives way to the shore over shore_fade blocks above sea level.
 * The court floor stands raise blocks above the highest rise out to the outer ring.
 */
public record MoundGround(int innerRadius, int outerRadius, int terraceDrop, int raise, float runPerBlock, int runMin, int runMax,
                          float raggedness, int shoreFade, int clearAbove, int fillDepth, Identifier footing) {
    public static final MoundGround HIMRING = new MoundGround(33, 66, 3, 2, 4, 24, 64, 0.2f, 4, 16, 64, MiddleEarth.id("cobbled_gneiss"));

    private static final int SAMPLE_STEP = 4;
    private static final int FOOT_SAMPLES = 32;
    private static final int FOOT_OUT = 8;

    public static final Codec<MoundGround> CODEC = RecordCodecBuilder.<MoundGround>create(i -> i.group(
            Codec.intRange(1, 512).optionalFieldOf("inner_radius", HIMRING.innerRadius).forGetter(MoundGround::innerRadius),
            Codec.intRange(1, 512).optionalFieldOf("outer_radius", HIMRING.outerRadius).forGetter(MoundGround::outerRadius),
            Codec.intRange(0, 64).optionalFieldOf("terrace_drop", HIMRING.terraceDrop).forGetter(MoundGround::terraceDrop),
            Codec.intRange(0, 64).optionalFieldOf("raise", HIMRING.raise).forGetter(MoundGround::raise),
            Codec.floatRange(0, 16).optionalFieldOf("run_per_block", HIMRING.runPerBlock).forGetter(MoundGround::runPerBlock),
            Codec.intRange(1, 256).optionalFieldOf("run_min", HIMRING.runMin).forGetter(MoundGround::runMin),
            Codec.intRange(1, 256).optionalFieldOf("run_max", HIMRING.runMax).forGetter(MoundGround::runMax),
            Codec.floatRange(0, 0.9f).optionalFieldOf("raggedness", HIMRING.raggedness).forGetter(MoundGround::raggedness),
            Codec.intRange(1, 64).optionalFieldOf("shore_fade", HIMRING.shoreFade).forGetter(MoundGround::shoreFade),
            Codec.intRange(0, 128).optionalFieldOf("clear_above", HIMRING.clearAbove).forGetter(MoundGround::clearAbove),
            Codec.intRange(0, 256).optionalFieldOf("fill_depth", HIMRING.fillDepth).forGetter(MoundGround::fillDepth),
            Identifier.CODEC.optionalFieldOf("footing", HIMRING.footing).forGetter(MoundGround::footing)
    ).apply(i, MoundGround::new)).validate(MoundGround::validate);

    private static DataResult<MoundGround> validate(MoundGround ground) {
        if (ground.innerRadius > ground.outerRadius) return DataResult.error(() -> "inner_radius must not exceed outer_radius");
        if (ground.runMin > ground.runMax) return DataResult.error(() -> "run_min must not exceed run_max");
        return DataResult.success(ground);
    }

    // how far from the centre the mound reaches, the longest ragged fall included
    public int reach() {
        return outerRadius + Math.round(runMax * (1 + raggedness)) + 2;
    }

    // octagon distance: the walls run along its level lines
    public static double oct(int dx, int dz) {
        int ax = Math.abs(dx), az = Math.abs(dz);
        return Math.max(Math.max(ax, az), (ax + az) / Math.sqrt(2));
    }

    public boolean inCourt(int dx, int dz) {
        return oct(dx, dz) <= innerRadius;
    }

    public boolean inWalls(int dx, int dz) {
        return oct(dx, dz) <= outerRadius;
    }

    // the court floor (first air) over x, z: raise above the highest rise out to the outer ring
    public int floorAt(int x, int z) {
        float top = Float.NEGATIVE_INFINITY;
        for (int dx = -outerRadius; dx <= outerRadius; dx += SAMPLE_STEP)
            for (int dz = -outerRadius; dz <= outerRadius; dz += SAMPLE_STEP)
                top = Math.max(top, MiddleEarthHeightMap.getHeight(x + dx, z + dz));
        return (int) (1 + raise + terraceDrop + MiddleEarthChunkGenerator.DIRT_HEIGHT + top);
    }

    // the length of the fall for a court floor at floor over x, z: per_block times the rise over the ground just outside
    public float run(int x, int z, int floor) {
        float sum = 0;
        int r = outerRadius + FOOT_OUT;
        for (int i = 0; i < FOOT_SAMPLES; i++) {
            double a = i * 2 * Math.PI / FOOT_SAMPLES;
            sum += MiddleEarthChunkGenerator.DIRT_HEIGHT + MiddleEarthHeightMap.getHeight(x + (int) Math.round(r * Math.cos(a)), z + (int) Math.round(r * Math.sin(a)));
        }
        float rise = floor - terraceDrop - 1 - sum / FOOT_SAMPLES;
        return MathHelper.clamp(runPerBlock * rise, runMin, runMax);
    }

    // the ground height at x, z (relative to DIRT_HEIGHT, as the height map gives it), from the height there so far
    public float shape(BlockPos center, int floor, float run, int x, int z, float height) {
        int dx = x - center.getX(), dz = z - center.getZ();
        int reach = reach();
        if (Math.abs(dx) > reach || Math.abs(dz) > reach) return height;
        double d = oct(dx, dz);
        float level = (d <= innerRadius ? floor : floor - terraceDrop) - 1 - MiddleEarthChunkGenerator.DIRT_HEIGHT;
        if (d <= outerRadius) return level;
        double length = run * ragged(center, dx, dz);
        double round = MathHelper.lerp(MathHelper.clamp((d - outerRadius) / length, 0, 1), d, Math.sqrt((double) dx * dx + dz * dz));
        double s = MathHelper.clamp((round - outerRadius) / length, 0, 1);
        float hold = (float) (1 - s * s * (3 - 2 * s));
        float shore = MathHelper.clamp((MiddleEarthChunkGenerator.DIRT_HEIGHT + height - MiddleEarthChunkGenerator.WATER_HEIGHT) / shoreFade, 0, 1);
        return height + (level - height) * hold * shore;
    }

    private double ragged(BlockPos center, int dx, int dz) {
        double a = Math.atan2(dz, dx);
        double phase = (center.asLong() & 1023) / 163.0;
        return 1 + raggedness * (0.65 * Math.sin(3 * a + phase) + 0.35 * Math.sin(7 * a + 2.3 * phase));
    }
}

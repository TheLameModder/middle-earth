package net.sevenstars.middleearth.features.generation.chunkgen;

import net.minecraft.registry.RegistryKey;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.world.biome.Biome;
import net.sevenstars.middleearth.block.registration.BlockRegistryME;
import net.sevenstars.middleearth.features.generation.biomes.SlopeMap;
import net.sevenstars.middleearth.common.weather.Climate;
import net.sevenstars.middleearth.common.weather.ClimateData;
import net.sevenstars.middleearth.config.WeatherConfigME;

// Where snow lies, from the climate's mean temperature at the ground (latitude, region, height), not from the biome.
// Below the snow line temperature snow lasts; between it and the patchy temperature lie patchy snow and snowy grass,
// wavering so the line never follows a contour. Steep faces keep their rock with snow on each ledge. Above freezing a
// biome's own painted snow is taken away. The dry northern and eastern ranges, where little snow falls, have their
// lasting-snow line from the climate data (snow_line, snow_lift), blended over about 1.5 km and applied to the
// range's own ground only. The ash lands never take snow.
public final class Snowline {
    public static final int NONE = Integer.MAX_VALUE;
    public static final float STEEP = 50;
    // 0 none, 1 snow cover, 2 rock with snow on the ledge, 3 snowy grass, 4 too warm for any snow
    public static final int BARE = 0, SNOW = 1, LEDGE = 2, SNOWY_GRASS = 3, WARM = 4;

    private Snowline() {}

    // the range lines move snow on the ranges themselves only: a plain beside a range keeps the climate's own snow,
    // so no edge is drawn across it where the range's correction fades out
    private static float temperature(RegistryKey<Biome> key, int x, int z, float y) {
        double waver = valueNoise(x / 170.0, z / 170.0) * 0.7 + valueNoise(x / 47.0, z / 47.0) * 0.3;
        float b = ClimateData.of(key).snowCorrected() ? Climate.snowBias(x, z) : 0;
        return Climate.mean(x, y, z) + b + (float) (waver * 3 - 1.5);
    }

    /** whether snow lies at least patchily here: the cover class is snow, ledge snow or snowy grass, never bare */
    public static boolean patchy(RegistryKey<Biome> key, int x, int z, float y) {
        return !ClimateData.of(key).ashLand() && temperature(key, x, z, y) < WeatherConfigME.PATCHY_SNOW_TEMP;
    }

    /** whether snow lasts all year here */
    public static boolean lasting(RegistryKey<Biome> key, int x, int z, float y) {
        return !ClimateData.of(key).ashLand() && temperature(key, x, z, y) < WeatherConfigME.SNOW_LINE_TEMP;
    }

    public static int at(RegistryKey<Biome> key, int x, int z, float y, float angle) {
        // ash falls in the ash lands, never snow
        if (ClimateData.of(key).ashLand()) return WARM;
        float t = temperature(key, x, z, y);
        if (t >= WeatherConfigME.PATCHY_SNOW_TEMP + 1) return WARM;
        if (t >= WeatherConfigME.PATCHY_SNOW_TEMP) return BARE;
        if (t < WeatherConfigME.SNOW_LINE_TEMP) return angle < STEEP ? SNOW : LEDGE;
        // the band just below freezing: snow in drifts and hollows, the rest snowy grass
        float share = (WeatherConfigME.PATCHY_SNOW_TEMP - t) / (WeatherConfigME.PATCHY_SNOW_TEMP - WeatherConfigME.SNOW_LINE_TEMP);
        if (valueNoise(x / 23.0 + 91, z / 23.0 - 17) < share) return angle < STEEP ? SNOW : LEDGE;
        return SNOWY_GRASS;
    }

    // the same cover as a share for far views, fading through the patchy band, and steep faces keep a fifth of their
    // rock (the near block rings draw them 80% white), so a slope never flickers between snow and stone
    public static float cover(RegistryKey<Biome> key, int x, int z, float y, float angle) {
        if (ClimateData.of(key).ashLand()) return 0;
        float t = temperature(key, x, z, y);
        float h = smooth((WeatherConfigME.PATCHY_SNOW_TEMP - t) / (WeatherConfigME.PATCHY_SNOW_TEMP - WeatherConfigME.SNOW_LINE_TEMP));
        return h * (1 - 0.2f * smooth((angle - STEEP + 10) / 20f));
    }

    /** the ground a biome's painted snow stands in for when it is too warm to lie: its first slope block that isn't snow */
    public static Block thawed(SlopeMap slopes, Block fallback) {
        for (SlopeMap.SlopeData d : slopes.slopeDatas) {
            if (d.block != Blocks.SNOW_BLOCK && d.block != Blocks.POWDER_SNOW && d.block != BlockRegistryME.SNOWY_GRASS_BLOCK) return d.block;
        }
        return fallback;
    }

    private static float smooth(float t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    private static double valueNoise(double x, double z) {
        int xi = (int) Math.floor(x), zi = (int) Math.floor(z);
        double fx = x - xi, fz = z - zi;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double a = lattice(xi, zi), b = lattice(xi + 1, zi), c = lattice(xi, zi + 1), d = lattice(xi + 1, zi + 1);
        return (a + (b - a) * fx) * (1 - fz) + (c + (d - c) * fx) * fz;
    }

    private static double lattice(int x, int z) {
        long h = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return (h & 0xFFFFFF) / (double) 0xFFFFFF;
    }
}

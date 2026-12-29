package net.sevenstars.middleearth.features.curing;

import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.common.weather.ClimateData;
import net.sevenstars.middleearth.config.GameplayConfigME;

/**
 * How fast the land lets a rack dry, in percent: faster where the climate data marks desert or ash land, slower in the
 * biomes tagged damp_drying (marshes and swamps), normal elsewhere.
 */
public final class DryingClimate {
    public static final TagKey<Biome> DAMP = TagKey.of(RegistryKeys.BIOME, MiddleEarth.id("damp_drying"));
    public static final int NORMAL = 100;

    private DryingClimate() {
    }

    public static int percent(World world, BlockPos pos) {
        RegistryEntry<Biome> biome = world.getBiome(pos);
        RegistryKey<Biome> key = biome.getKey().orElse(null);
        ClimateData.Entry climate = ClimateData.of(key);
        return percent(climate.desert() || climate.ashLand(), biome.isIn(DAMP));
    }

    public static int percent(boolean dry, boolean damp) {
        if (dry) return GameplayConfigME.DRY_CLIMATE_PERCENT;
        return damp ? GameplayConfigME.DAMP_CLIMATE_PERCENT : NORMAL;
    }
}

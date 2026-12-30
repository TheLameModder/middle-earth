package net.sevenstars.middleearth.common.weather.datagen;

import net.minecraft.registry.RegistryKey;
import net.minecraft.world.biome.Biome;

import java.util.ArrayList;
import java.util.List;

import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.*;

/**
 * Datagen: the biome fog. The range is the fog in rain or snow and the clear range the fog under a clear sky (the
 * same when unset), both as fractions of the view distance; the underground range is in blocks from the camera.
 */
final class FogContent {
    private final List<Fog> entries = new ArrayList<>();

    private FogContent() {
    }

    static List<Fog> entries() {
        FogContent content = new FogContent();
        content.fogs();
        return content.entries;
    }

    private void fogs() {
        fog("barrow_downs", BARROW_DOWNS).range(0F, 0.3F);
        fog("caradhras", CARADHRAS, CARADHRAS_PEAKS).range(0F, 0.35F).clear(0.5F, 1F);
        fog("caves", BASIC_CAVE, DOLOMITE_CAVE, DRIPSTONE_CAVE, FUNGUS_CAVE, GLOWWORM_GROTTO, GNAWED_TUNNELS,
            ICE_CAVE, IZHERABAN_CAVE, LIMESTONE_CAVE, LUSH_CAVE, MITHRIL_CAVE, MOUNTAIN_CAVE, NAMELESS_DEEPS)
            .underground(50F, 105F);
        fog("dark_mirkwood", DARK_MIRKWOOD).range(0.1F, 0.45F);
        fog("dark_mirkwood_edge", DARK_MIRKWOOD_EDGE).range(0.1F, 0.5F);
        fog("dead_marshes", DEAD_MARSHES, DEAD_MARSHES_WATER).range(0F, 0.45F);
        fog("dol_guldur", DOL_GULDUR).range(0F, 0.4F);
        fog("dunland", DUNLAND).range(0.2F, 0.95F);
        fog("dunland_foothills", DUNLAND_FOOTHILLS).range(0F, 0.6F);
        fog("forodwaith", FORODWAITH).range(0F, 0.5F);
        fog("gorgoroth", GORGOROTH, GORGOROTH_ASHEN_WOODS, GORGOROTH_DELTA, UDUN).range(0.1F, 0.6F);
        fog("long_marshes", LONG_MARSHES).range(0.1F, 0.7F);
        fog("mirkwood", MIRKWOOD, NORTHERN_MIRKWOOD_MARSHES, NORTHERN_MIRKWOOD_SWAMP).range(0.1F, 0.7F);
        fog("mirkwood_edge", MIRKWOOD_EDGE).range(0.15F, 0.8F);
        fog("mirkwood_foothills", MIRKWOOD_FOOTHILLS).range(0.2F, 0.8F);
        fog("mirkwood_marshes", MIRKWOOD_MARSHES, WEBBED_WOODS).range(0.1F, 0.6F);
        fog("mirkwood_swamp", MIRKWOOD_SWAMP).range(0.15F, 0.7F);
        fog("misty_mountains", MISTY_MOUNTAINS, MISTY_MOUNTAINS_PEAKS).range(-0.1F, 0.2F).clear(0.45F, 1F);
        fog("mordor", BLIGHTED_RIVER, MORDOR, MORDOR_ASHEN_FOREST, MORDOR_HILL, MORDOR_WASTES, TOROGWAITH)
            .range(0.15F, 0.7F);
        fog("morgul_forest", MORGUL_FOREST).range(0.05F, 0.55F);
        fog("morgul_vale", MORGUL_RIVER, MORGUL_VALE).range(0F, 0.5F);
        fog("mount_doom", MOUNT_DOOM, MOUNT_DOOM_PIT).range(0.05F, 0.5F);
        fog("nindalf", NINDALF).range(0.05F, 0.6F);
        fog("old_forests", FANGORN, THE_OLD_FOREST).range(0.1F, 0.6F);
        fog("taur_nu_fuin", TAUR_NU_FUIN).range(-0.05F, 0.3F);
        fog("tol_morwen", TOL_MORWEN).range(0F, 0.25F);
        fog("trollshaws", TROLLSHAWS).range(0.15F, 0.75F);
        fog("webbed_dark_woods", WEBBED_DARK_WOODS).range(0.05F, 0.45F);
    }

    @SafeVarargs
    private Fog fog(String name, RegistryKey<Biome>... biomes) {
        Fog fog = new Fog(name, List.of(biomes));
        entries.add(fog);
        return fog;
    }

    static final class Fog extends WeatherDataProvider.Entry {
        Fog(String name, List<RegistryKey<Biome>> biomes) {
            super(name, biomes);
        }

        Fog range(float start, float end) {
            put("start", start);
            put("end", end);
            return this;
        }

        Fog clear(float start, float end) {
            put("clear_start", start);
            put("clear_end", end);
            return this;
        }

        Fog underground(float start, float end) {
            put("underground_start", start);
            put("underground_end", end);
            return this;
        }
    }
}
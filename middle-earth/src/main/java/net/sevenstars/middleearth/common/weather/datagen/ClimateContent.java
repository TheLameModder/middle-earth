package net.sevenstars.middleearth.common.weather.datagen;

import net.sevenstars.middleearth.common.weather.datagen.ClimateFiles.Area;
import net.sevenstars.middleearth.common.weather.datagen.ClimateFiles.Climate;
import net.sevenstars.middleearth.common.weather.datagen.ClimateFiles.Latitude;
import net.sevenstars.middleearth.common.weather.datagen.ClimateFiles.Pressure;
import net.sevenstars.middleearth.common.weather.datagen.ClimateFiles.SnowLift;
import net.sevenstars.middleearth.common.weather.datagen.ClimateFiles.Wind;

import java.util.List;
import java.util.function.BiConsumer;

import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.*;

/**
 * The bundled climate, latitude, wind and pressure files, by file name. Temperatures are in degrees, distances in blocks,
 * bearings in degrees the wind blows from.
 */
public final class ClimateContent {
    private ClimateContent() {
    }

    private static final String HIGH = "high", LOW = "low";

    public static void climate(BiConsumer<String, Climate> files) {
        files.accept("ash_lands", Climate.of(DAGORLAD, DESOLATED_LANDS, EPHEL_DUATH, EPHEL_DUATH_BASE, EPHEL_DUATH_PEAKS, ERED_LITHUI, ERED_LITHUI_BASE,
                ERED_LITHUI_PEAKS, GORGOROTH, GORGOROTH_ASHEN_WOODS, GORGOROTH_DELTA, MORDOR, MORDOR_ASHEN_FOREST, MORDOR_HILL,
                MORDOR_WASTES, MOUNT_DOOM, MOUNT_DOOM_PIT, UDUN).withAshLand());
        files.accept("coasts", Climate.of(BELFALAS_BEACH, WESTERN_SHORES, NORTHERN_SHINGLE, LINDON_SHORES, LINDON_SHORES_CLIFFS, LEBENNIN_SHORES, LONG_LAKE_SHORES,
                NEN_HITHOEL_SHORES, OCEAN, OCEAN_COAST, SEA_OF_RHUN, SARN_GEBIR_SHORES, TOLFALAS).temperature(1, 2));
        files.accept("deserts", Climate.of(HARAD_DESERT, HARAD_GREAT_DUNES, HARAD_STONE_BADLANDS).withDesert());
        files.accept("dust_storms", Climate.of(HARAD_DESERT).withDustStorms());
        files.accept("east_plains", Climate.of(BROWN_LANDS, DAGORLAD, DESOLATED_LANDS, RHUN, RHUN_FIELD, RHUN_FOREST, RHUN_HIDDEN_BLOSSOM).temperature(0, 7));
        files.accept("far_north", Climate.of(FORODWAITH, FROZEN_OCEAN, FROZEN_POND, OLD_ANGMAR_FROZEN_HILL, SOUTHERN_FOROCHEL, WITHERED_HEATH).temperature(-3, 5));
        files.accept("harad", Climate.of(CORSAIR_COASTS, HARAD, HARAD_WOODS, HARONDOR, UMBAR, UMBAR_WOODS).temperature(2, 7));
        files.accept("harad_desert", Climate.of(HARAD_DESERT, HARAD_GREAT_DUNES, HARAD_STONE_BADLANDS, HARAD_OASIS, OASIS).temperature(4, 16));
        files.accept("khand", Climate.of(KHAND, KHAND_SCRUB, KHAND_UPLANDS, KHAND_SALT_FLATS, KHAND_GROVES).temperature(3, 12));
        files.accept("lakes_and_rivers", Climate.of(ANORIEN_RIVERSIDE, DEAD_MARSHES, DEAD_MARSHES_WATER, EMYN_MUIL_POND, ETHIR_ANDUIN_RIVER_DELTA, MIRKWOOD_RIVER,
                DALE_RIVERSIDE, LONG_LAKE, LAKE_EVENDIM, LONG_MARSHES, GREAT_RIVER, MANGROVE_POND, MIRKWOOD_MARSHES, MIRRORMERE_LAKE, MORGUL_RIVER,
                NORTHERN_MIRKWOOD_MARSHES, POND, RIVER, RIVER_RUNNING, WOODLAND_RIVER, MARSH_RIVER, SOUTHERN_RIVER, COLD_RIVER,
                BLIGHTED_RIVER, WASTE_POND).temperature(0, 3.5));
        files.accept("mordor", Climate.of(GORGOROTH, GORGOROTH_ASHEN_WOODS, GORGOROTH_DELTA, MORDOR, MORDOR_ASHEN_FOREST, MORDOR_HILL, MORDOR_WASTES, UDUN).temperature(6, 8));
        files.accept("mount_doom", Climate.of(MOUNT_DOOM, MOUNT_DOOM_PIT).temperature(12, 6));
        files.accept("nurn", Climate.of(NURN, NURN_FOREST, NURN_HILL, NURN_EDGE, NURN_EDGE_WOODS, NURN_RIVER, NURN_SEA).temperature(3, 7));
        files.accept("open_sea", Climate.of(OCEAN, OCEAN_COAST).withNeverFreezes());
        files.accept("seas", Climate.of(FROZEN_OCEAN, OCEAN, OCEAN_COAST).withSea());
        files.accept("snow_blue_mountains", Climate.of(BLUE_MOUNTAINS_FOOTHILLS, BLUE_MOUNTAINS_BASE, BLUE_MOUNTAINS, BLUE_MOUNTAINS_HIGH_LANDS, BLUE_MOUNTAINS_PEAKS,
                BLUE_MOUNTAINS_WOODS)
                .withSnowLift(new SnowLift(List.of(0.0, 200000.0), List.of(66.0, 66.0), 534, List.of(0.0, 1.0))));
        files.accept("snow_grey_mountains", Climate.of(GREY_MOUNTAINS, GREY_MOUNTAINS_BASE, GREY_MOUNTAINS_PEAKS, MOUNT_GUNDABAD_BASE, MOUNT_GUNDABAD, MOUNT_GUNDABAD_PEAKS,
                WITHERED_HEATH).withSnowLine(534));
        files.accept("snow_iron_hills", Climate.of(IRON_HILLS_PLAINS, IRON_FOOTHILLS, IRON_HILLS_BASE, IRON_HILLS, IRON_HILLS_PEAKS).withSnowLine(366));
        files.accept("snow_lonely_mountain", Climate.of(LONELY_MOUNTAIN_FOOTHILLS, LONELY_MOUNTAIN_BASE, LONELY_MOUNTAIN, LONELY_MOUNTAIN_PEAKS, LONELY_MOUNTAIN_TAIGA).withSnowLine(420));
        files.accept("snow_misty_mountains", Climate.of(CARADHRAS_BASE, CARADHRAS, CARADHRAS_PEAKS, CELEBDIL_BASE, CELEBDIL, CELEBDIL_PEAKS, FANUIDHOL_BASE, FANUIDHOL,
                FANUIDHOL_PEAKS, MISTY_MOUNTAINS_BASE, MISTY_MOUNTAINS, MISTY_MOUNTAINS_PEAKS)
                .withSnowLift(new SnowLift(List.of(32000.0, 46400.0, 52800.0, 84800.0, 88960.0, 91520.0, 96000.0, 99200.0), List.of(70.0, 70.0, 62.0, 62.0, 52.0, 24.0, 6.0, 0.0), 534, List.of(46000.0, 62000.0))));
        files.accept("tundra", Climate.of(TUNDRA).temperature(6, 6).withSeaAir(-1));
        files.accept("western_sea_air", Climate.of(BLUE_MOUNTAINS_FOOTHILLS, BLUE_MOUNTAINS_BASE, BLUE_MOUNTAINS, BLUE_MOUNTAINS_HIGH_LANDS, BLUE_MOUNTAINS_PEAKS,
                BLUE_MOUNTAINS_WOODS, LINDON_SHORES, LINDON_SHORES_CLIFFS, LINDON, LINDON_FOREST, LINDON_HIDDEN_BLOSSOM, LINDON_MEADOW).withSeaAir(1));
    }

    public static void latitude(BiConsumer<String, Latitude> files) {
        files.accept("world", new Latitude(List.of(0.0, 17000.0, 36000.0, 38400.0, 42500.0, 47000.0, 60000.0, 110000.0, 160000.0, 192000.0),
                List.of(-24.0, -16.0, -9.0, -6.0, 4.0, 6.0, 10.0, 15.0, 19.0, 26.0), 110000, 170000));
    }

    public static void wind(BiConsumer<String, Wind> files) {
        files.accept("default", Wind.everywhere(285, 50, 1));
        files.accept("eriador", Wind.zone(Area.ellipse(67200, 68800, 28000, 30000, 16000), 280, 50, 1, 6000));
        files.accept("forochel", Wind.zone(Area.ellipse(57600, 17900, 32000, 14000, 12000), 70, 40, 1, 4000));
        files.accept("harad", Wind.zone(Area.ellipse(137600, 160000, 48000, 28000, 14000), 65, 25, 1.1, 8000));
        files.accept("mordor", Wind.zone(Area.ellipse(144000, 112000, 17000, 12000, 7000), 90, 35, 0.8, 2000));
        files.accept("rhovanion", Wind.zone(Area.ellipse(134400, 60800, 34000, 22000, 16000), 270, 55, 0.9, 6000));
        files.accept("umbar", Wind.zone(Area.circle(108800, 148000, 14000, 10000), 50, 25, 1.2, 8000));
    }

    public static void pressure(BiConsumer<String, Pressure> files) {
        files.accept("belegaer_lows", Pressure.moving(LOW, Area.ellipse(22000, 70000, 22000, 45000, 15000),
                1.1, 275, 1.3, 1.2, 1.25, 8000));
        files.accept("harad_high", Pressure.steady(HIGH, Area.circle(137600, 158000, 36000), 0.55, 8000));
        files.accept("highs", Pressure.everywhere(HIGH));
        files.accept("lows", Pressure.everywhere(LOW));
    }
}

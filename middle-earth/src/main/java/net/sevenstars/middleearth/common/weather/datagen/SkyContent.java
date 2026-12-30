package net.sevenstars.middleearth.common.weather.datagen;

import net.minecraft.registry.RegistryKey;
import net.minecraft.world.biome.Biome;

import java.util.ArrayList;
import java.util.List;

import static net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME.*;

/**
 * Datagen: the sky profiles. Each names its biomes and the cloud deck over them; a key left unset keeps the
 * profile default. The fallbacks are the sky off the map's named lands, over open water and on the peaks.
 */
final class SkyContent {
    private final List<Sky> entries = new ArrayList<>();

    private SkyContent() {
    }

    static List<Sky> entries() {
        SkyContent content = new SkyContent();
        content.fallbacks();
        content.eriador();
        content.rhovanion();
        content.south();
        return content.entries;
    }

    private void fallbacks() {
        sky("default").coverage(0.45F).darkness(0.1F).tint(1F, 1F, 1F).base(320).thickness(100).standsOverAll();
        sky("peaks", BLUE_MOUNTAINS_PEAKS, CARADHRAS_PEAKS, CELEBDIL_PEAKS, EMYN_MUIL_PEAKS, EPHEL_DUATH_PEAKS,
            ERED_LITHUI_PEAKS, FANUIDHOL_PEAKS, GREY_MOUNTAINS_PEAKS, IRON_HILLS_PEAKS, LONELY_MOUNTAIN_PEAKS,
            MIRKWOOD_MOUNTAINS_PEAKS, MISTY_MOUNTAINS_PEAKS, MOUNT_DOOM, MOUNT_GUNDABAD_PEAKS, WHITE_MOUNTAINS_PEAKS)
            .peak();
        sky("rivers_and_ponds", RIVER, RIVER_RUNNING, POND, MIRRORMERE_LAKE).keepsSurroundingSky();
        sky("open_sea", OCEAN, OCEAN_COAST, ETHIR_ANDUIN, ETHIR_ANDUIN_RIVER_DELTA, BELFALAS_BEACH, WESTERN_SHORES,
            NORTHERN_SHINGLE, MANGROVE_POND).coverage(0.45F).darkness(0.08F).tint(0.97F, 0.99F, 1F).base(320)
            .thickness(110).haze(0.3F).sea(1F).offMap();
    }

    private void eriador() {
        sky("angmar", OLD_ANGMAR, OLD_ANGMAR_FOREST, OLD_ANGMAR_COLD_HILL, OLD_ANGMAR_FROZEN_HILL).coverage(0.9F)
            .darkness(0.6F).tint(0.78F, 0.8F, 0.88F).base(280).thickness(140).rainBias(0.4F).gloom(0.5F).cold(0.6F);
        sky("barrow_downs", BARROW_DOWNS).coverage(0.65F).darkness(0.3F).tint(0.9F, 0.92F, 0.96F).base(300)
            .thickness(90).mist(1F);
        sky("dunland", DUNLAND, DUNLAND_FOOTHILLS, DUNLAND_HILLS, NORTHERN_DUNLAND_GLADE, ENEDWAITH, ENEDWAITH_FIELD,
            ENEDWAITH_WHEAT_FIELD, MINHIRIATH, MINHIRIATH_WHEAT_FIELD, DRUWAITH_IAUR).coverage(0.7F).darkness(0.3F)
            .tint(0.92F, 0.94F, 0.96F).base(300).thickness(110).mist(0.6F).rainBias(0.3F);
        sky("eregion", EREGION, EREGION_FOREST, EREGION_GLADE).coverage(0.22F).darkness(0F).tint(1F, 1F, 0.98F)
            .base(340).thickness(60);
        sky("fallen_arnor", OLD_ARTHEDAIN, OLD_ARTHEDAIN_FOREST, OLD_ARTHEDAIN_MEADOW, OLD_ARTHEDAIN_FOOTHILL,
            OLD_CARDOLAN, OLD_CARDOLAN_FOREST, OLD_CARDOLAN_HILL, OLD_RHUDAUR, OLD_RHUDAUR_FOREST, OLD_RHUDAUR_HILL,
            NORTH_DOWNS, TROLLSHAWS, THE_ANGLE, HILLS_OF_EVENDIM, HIGH_MOOR, HIGH_MOOR_VALE, HIGH_MOOR_HILLS,
            THE_WHITE_DOWNS).coverage(0.6F).darkness(0.25F).tint(0.94F, 0.95F, 0.97F).base(310).thickness(100)
            .mist(0.6F);
        sky("forodwaith", FORODWAITH, SOUTHERN_FOROCHEL, TUNDRA, FROZEN_OCEAN, FROZEN_POND, NORTHERN_WASTELANDS)
            .coverage(0.85F).darkness(0.2F).tint(0.92F, 0.95F, 1F).base(260).thickness(120).mist(0.7F).cold(1F);
        sky("high_ranges", MISTY_MOUNTAINS_BASE, MISTY_MOUNTAINS, MISTY_MOUNTAINS_PEAKS, BLUE_MOUNTAINS_FOOTHILLS,
            BLUE_MOUNTAINS_BASE, BLUE_MOUNTAINS, BLUE_MOUNTAINS_HIGH_LANDS, BLUE_MOUNTAINS_PEAKS,
            BLUE_MOUNTAINS_WOODS, WHITE_MOUNTAINS_BASE, WHITE_MOUNTAINS, WHITE_MOUNTAINS_PEAKS, CELEBDIL_BASE,
            CELEBDIL, CELEBDIL_PEAKS, FANUIDHOL_BASE, FANUIDHOL, FANUIDHOL_PEAKS).coverage(0.65F).darkness(0.22F)
            .tint(0.97F, 0.98F, 1F).base(400).thickness(150).mist(0.5F).caps(1.2F).cold(0.55F);
        sky("himring", HIMRING_SLOPES, HIMRING_CROWN, BELERIAND_ISLAND).coverage(0.25F).darkness(0F)
            .tint(0.96F, 0.98F, 1F).base(350).thickness(60).wisps(0.8F).sea(0.7F);
        sky("lindon", LINDON, LINDON_FOREST, LINDON_HIDDEN_BLOSSOM, LINDON_MEADOW, LINDON_SHORES,
            LINDON_SHORES_CLIFFS).coverage(0.25F).darkness(0F).tint(0.97F, 0.99F, 1F).base(350).thickness(60)
            .haze(0.4F).wisps(0.8F).sea(0.5F);
        sky("old_forest", THE_OLD_FOREST).coverage(0.7F).darkness(0.3F).tint(0.9F, 0.95F, 0.88F).base(300)
            .thickness(90).mist(0.9F);
        sky("shire", SHIRE, SHIRE_EDGE, SHIRE_FOREST, SHIRE_HILLS, SHIRE_WOODS, THE_WOLD, THE_WOLD_WHEAT_FIELD)
            .coverage(0.35F).darkness(0F).tint(1F, 0.99F, 0.96F).base(330).thickness(80).mist(0.6F);
        sky("tol_fuin", TOL_FUIN_HIGHLANDS, TAUR_NU_FUIN).coverage(0.9F).darkness(0.7F).tint(0.72F, 0.74F, 0.82F)
            .base(280).thickness(130).mist(0.9F).sea(0.5F).gloom(1F);
        sky("tol_morwen", TOL_MORWEN).coverage(0.75F).darkness(0.3F).tint(0.86F, 0.88F, 0.9F).base(285).thickness(100)
            .mist(0.9F).rainBias(0.4F).sea(0.7F);
    }

    private void rhovanion() {
        sky("anduin_vales", ANDUIN_VALES, ANDUIN_VALES_FOREST, GREAT_RIVER, EASTERN_RHOVANION,
            EASTERN_RHOVANION_FOREST, SOUTHEAST_RHOVANION, SOUTHEAST_RHOVANION_FIELD, NORTHERN_RHOVANION_FOREST,
            NORTHERN_RHOVANION_HILLS).coverage(0.45F).darkness(0.08F).tint(1F, 1F, 1F).base(320).thickness(100)
            .mist(0.8F);
        sky("brown_lands", BROWN_LANDS).coverage(0.4F).darkness(0.15F).tint(0.95F, 0.88F, 0.75F).base(340)
            .thickness(70).haze(0.6F).dust(0.45F);
        sky("caradhras", CARADHRAS_BASE, CARADHRAS, CARADHRAS_PEAKS).coverage(0.8F).darkness(0.4F)
            .tint(0.9F, 0.93F, 1F).base(400).thickness(160).mist(0.4F).caps(1.6F).rainBias(0.5F).cold(0.85F);
        sky("dale_erebor", DALE, DALE_FOREST, DALE_MEADOW, DALE_CITY, DALE_RIVERSIDE, LONG_LAKE, LONG_LAKE_SHORES,
            LONELY_MOUNTAIN_FOOTHILLS, LONELY_MOUNTAIN_BASE, LONELY_MOUNTAIN, LONELY_MOUNTAIN_PEAKS,
            LONELY_MOUNTAIN_TAIGA).coverage(0.6F).darkness(0.15F).tint(0.92F, 0.96F, 1F).base(380).thickness(90)
            .mist(0.5F).caps(0.8F).cold(0.35F);
        sky("dol_guldur", DARK_MIRKWOOD, DARK_MIRKWOOD_EDGE, DOL_GULDUR, DOL_GULDUR_HILL, WEBBED_WOODS,
            WEBBED_DARK_WOODS, DARK_ANDUIN_VALES).coverage(0.97F).darkness(0.8F).tint(0.62F, 0.66F, 0.62F).base(270)
            .thickness(150).mist(0.7F).gloom(1F);
        sky("dorwinion", DORWINION, DORWINION_LAVENDER_FIELD, DORWINION_HILLS).coverage(0.25F).darkness(0F)
            .tint(1F, 0.95F, 0.82F).base(360).thickness(70);
        sky("emyn_muil", EMYN_MUIL, EMYN_MUIL_CLIFFS, EMYN_MUIL_PEAKS, EMYN_MUIL_POND, NEN_HITHOEL,
            NEN_HITHOEL_RAPIDS, NEN_HITHOEL_SHORES, NEN_HITHOEL_FOREST, SARN_GEBIR_SHORES, SARN_GEBIR_WILDLANDS)
            .coverage(0.6F).darkness(0.25F).tint(0.93F, 0.95F, 0.97F).base(310).thickness(100).mist(0.7F);
        sky("fangorn", FANGORN, FANGORN_FOOTHILLS).coverage(0.75F).darkness(0.3F).tint(0.9F, 0.95F, 0.9F).base(290)
            .thickness(100).mist(0.9F);
        sky("grey_mountains", GREY_MOUNTAINS, GREY_MOUNTAINS_BASE, GREY_MOUNTAINS_PEAKS, GREY_ASHEN_WOODS,
            GREY_FOREST, GREY_PLAINS).coverage(0.75F).darkness(0.35F).tint(0.88F, 0.9F, 0.95F).base(390)
            .thickness(120).mist(0.4F).caps(1F).cold(0.75F);
        sky("gundabad", GUNDABAD_PLAINS, GUNDABAD_WOODS, MOUNT_GUNDABAD_BASE, MOUNT_GUNDABAD, MOUNT_GUNDABAD_PEAKS)
            .coverage(0.8F).darkness(0.5F).tint(0.82F, 0.84F, 0.88F).base(380).thickness(130).mist(0.4F).caps(0.8F)
            .cold(0.75F);
        sky("iron_hills", IRON_FOOTHILLS, IRON_HILLS_BASE, IRON_HILLS, IRON_HILLS_PEAKS).coverage(0.55F)
            .darkness(0.2F).tint(0.95F, 0.97F, 1F).base(380).thickness(110).mist(0.4F).caps(0.8F).cold(0.6F);
        sky("lorien", LOTHLORIEN, LOTHLORIEN_GLADE, LOTHLORIEN_BLOSSOM, LORIEN_EDGE).coverage(0.18F).darkness(0F)
            .tint(1F, 0.97F, 0.85F).base(360).thickness(50).wisps(0.9F);
        sky("mirkwood", MIRKWOOD, MIRKWOOD_EDGE, MIRKWOOD_FOOTHILLS, MIRKWOOD_MARSHES, MIRKWOOD_SWAMP,
            MIRKWOOD_RIVER, NORTHERN_MIRKWOOD_MARSHES, NORTHERN_MIRKWOOD_SWAMP, MIRKWOOD_MOUNTAINS_BASE,
            MIRKWOOD_MOUNTAINS, MIRKWOOD_MOUNTAINS_PEAKS).coverage(0.85F).darkness(0.45F).tint(0.82F, 0.9F, 0.8F)
            .base(290).thickness(120).mist(0.8F).gloom(0.7F);
        sky("rhun", RHUN, RHUN_FIELD, RHUN_FOREST, RHUN_HIDDEN_BLOSSOM, SEA_OF_RHUN, EAST_BIGHT).coverage(0.25F)
            .darkness(0.05F).tint(1F, 0.97F, 0.9F).base(370).thickness(70).haze(0.4F).dust(0.25F);
        sky("withered_heath", WITHERED_HEATH).coverage(0.7F).darkness(0.45F).tint(0.85F, 0.75F, 0.62F).base(300)
            .thickness(110).haze(0.6F).dust(0.3F).cold(0.4F);
        sky("woodland_realm", WOODLAND_REALM, WOODLAND_FOOTHILLS, WOODLAND_GLADE, AUTUMN_WOODLAND, WOODLAND_HILLS)
            .coverage(0.45F).darkness(0.05F).tint(0.98F, 1F, 0.92F).base(320).thickness(90).mist(0.5F);
    }

    private void south() {
        sky("dead_marshes", DEAD_MARSHES, DEAD_MARSHES_WATER, NINDALF, LONG_MARSHES, WASTE_POND).coverage(0.8F)
            .darkness(0.45F).tint(0.8F, 0.85F, 0.75F).base(290).thickness(100).mist(1F).gloom(0.4F);
        sky("gondor", GONDOR, GONDOR_FOREST, GONDOR_HILL, ANORIEN, ANORIEN_RIVERSIDE, ANORIEN_FOOTHILLS, LOSSARNACH,
            LOSSARNACH_CHERRY_BLOSSOM, LOSSARNACH_VALLEY, LOSSARNACH_VALLEY_RED, LOSSARNACH_VALLEY_ORANGE,
            LOSSARNACH_VALLEY_YELLOW, LOSSARNACH_VALLEY_GREEN, LEBENNIN, LEBENNIN_HILLS, LEBENNIN_SHORES, LAMEDON,
            LAMEDON_HILLS, BLACKROOT_VALE, BLACKROOT_FOREST, BELFALAS, BELFALAS_FOREST, BELFALAS_HILLS, TOLFALAS)
            .coverage(0.35F).darkness(0.02F).tint(1F, 0.99F, 0.95F).base(340).thickness(90);
        sky("gondor_east", PELENNOR_FIELDS, PELENNOR_WHEAT_FIELD, OSGILIATH).coverage(0.4F).darkness(0.1F)
            .tint(1F, 0.97F, 0.92F).base(340).thickness(90);
        sky("harad", HARAD, HARAD_DESERT, HARAD_GREAT_DUNES, HARAD_STONE_BADLANDS, HARAD_OASIS, HARAD_WOODS, OASIS,
            HARONDOR, TOROGWAITH).coverage(0.08F).darkness(0F).tint(1F, 0.96F, 0.86F).base(400).thickness(50)
            .haze(0.7F).dust(1F);
        sky("isengard", ISENGARD, ISENGARD_HILL, NAN_CURUNIR).coverage(0.8F).darkness(0.5F).tint(0.78F, 0.74F, 0.7F)
            .base(300).thickness(110).plume(0.6F);
        sky("ithilien", ITHILIEN, ITHILIEN_GLADE).coverage(0.35F).darkness(0.05F).tint(1F, 0.98F, 0.92F).base(340)
            .thickness(80).mist(0.5F);
        sky("ithilien_wastes", ITHILIEN_WASTES, ITHILIEN_WASTES_GLADE).coverage(0.65F).darkness(0.4F)
            .tint(0.8F, 0.76F, 0.7F).base(320).thickness(100).haze(0.5F).dust(0.3F);
        sky("khand", KHAND, KHAND_SCRUB, KHAND_UPLANDS, KHAND_SALT_FLATS, KHAND_GROVES).coverage(0.15F).darkness(0F)
            .tint(1F, 0.95F, 0.84F).base(380).thickness(60).haze(0.5F).dust(0.5F);
        sky("mordor", MORDOR, MORDOR_ASHEN_FOREST, MORDOR_HILL, MORDOR_WASTES, GORGOROTH, GORGOROTH_ASHEN_WOODS,
            GORGOROTH_DELTA, UDUN, DAGORLAD, DESOLATED_LANDS, EPHEL_DUATH, EPHEL_DUATH_BASE, EPHEL_DUATH_PEAKS,
            ERED_LITHUI, ERED_LITHUI_BASE, ERED_LITHUI_PEAKS).coverage(1F).darkness(0.85F).tint(0.55F, 0.45F, 0.4F)
            .base(300).thickness(160).ash(1F);
        sky("morgul_vale", MORGUL_VALE, MORGUL_FOREST, MORGUL_RIVER).coverage(0.9F).darkness(0.65F)
            .tint(0.7F, 0.82F, 0.72F).base(290).thickness(120).mist(0.8F).gloom(0.7F);
        sky("mount_doom", MOUNT_DOOM, MOUNT_DOOM_PIT).coverage(1F).darkness(0.9F).tint(0.6F, 0.4F, 0.32F).base(290)
            .thickness(180).ash(1F).plume(1F);
        sky("nurn", NURN, NURN_FOREST, NURN_HILL, NURN_EDGE, NURN_EDGE_WOODS, NURN_RIVER, NURN_SEA, EASTERN_NURN)
            .coverage(0.55F).darkness(0.25F).tint(0.88F, 0.84F, 0.78F).base(330).thickness(120).haze(0.3F);
        sky("rohan", ROHAN, ROHAN_FOREST, ROHAN_FIELD).coverage(0.4F).darkness(0.05F).tint(1F, 1F, 1F).base(340)
            .thickness(160);
        sky("umbar", UMBAR, UMBAR_WOODS, CORSAIR_COASTS).coverage(0.3F).darkness(0.05F).tint(1F, 0.98F, 0.92F)
            .base(350).thickness(90).haze(0.4F).dust(0.3F).sea(0.5F);
    }

    @SafeVarargs
    private Sky sky(String name, RegistryKey<Biome>... biomes) {
        Sky sky = new Sky(name, List.of(biomes));
        entries.add(sky);
        return sky;
    }

    static final class Sky extends WeatherDataProvider.Entry {
        Sky(String name, List<RegistryKey<Biome>> biomes) {
            super(name, biomes);
        }

        Sky coverage(float value) { put("coverage", value); return this; }
        Sky darkness(float value) { put("darkness", value); return this; }
        Sky tint(float red, float green, float blue) { put("tint", red, green, blue); return this; }
        Sky base(int height) { put("base", height); return this; }
        Sky thickness(int blocks) { put("thickness", blocks); return this; }
        Sky mist(float value) { put("mist", value); return this; }
        Sky caps(float value) { put("caps", value); return this; }
        Sky ash(float value) { put("ash", value); return this; }
        Sky plume(float value) { put("plume", value); return this; }
        Sky haze(float value) { put("haze", value); return this; }
        Sky wisps(float value) { put("wisps", value); return this; }
        Sky rainBias(float value) { put("rain_bias", value); return this; }
        Sky dust(float value) { put("dust", value); return this; }
        Sky sea(float value) { put("sea", value); return this; }
        Sky gloom(float value) { put("gloom", value); return this; }
        Sky cold(float value) { put("cold", value); return this; }

        // the profile for any biome no other file names
        Sky standsOverAll() { put("default", true); return this; }

        // also the sky beyond the map's edge
        Sky offMap() { put("off_map", true); return this; }

        // marks its biomes as peaks without giving them a sky of their own
        Sky peak() { put("peak", true); return this; }

        // its biomes take the sky of the land around them
        Sky keepsSurroundingSky() { put("own_sky", false); return this; }
    }
}
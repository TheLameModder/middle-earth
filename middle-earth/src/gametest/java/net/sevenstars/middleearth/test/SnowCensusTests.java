package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.sevenstars.middleearth.MiddleEarth;
import org.joml.Vector2d;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;
import net.minecraft.world.biome.Biome;
import net.sevenstars.middleearth.common.weather.Climate;
import net.sevenstars.middleearth.common.weather.ClimateData;
import net.sevenstars.middleearth.config.WeatherConfigME;
import net.sevenstars.middleearth.features.generation.chunkgen.MiddleEarthChunkGenerator;
import net.sevenstars.middleearth.features.generation.chunkgen.Snowline;
import net.sevenstars.middleearth.features.generation.chunkgen.map.MiddleEarthHeightMap;
import net.sevenstars.middleearth.features.generation.dimension.DimensionRegistryME;
import net.sevenstars.middleearth.features.generation.map.MiddleEarthMapRuntime;
import net.sevenstars.middleearth.features.generation.map.MiddleEarthMapConfigs;
import net.sevenstars.middleearth.features.generation.map.MiddleEarthMapUtils;
import net.sevenstars.middleearth.features.generation.placement.SitedSpread;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

/**
 * Where the snow line falls on the mountains, for checking it against the lore heights. Run only when asked
 * (-Dmiddleearth.snowCensus=true); other runs pass over it. Writes snow_census/<label>/census.txt: the weather values in use; for each named
 * summit (the Misty and northern Blue Mountains peaks, plus any "name x z" lines in snow_census/sites.txt) its height,
 * raw and snow means and cover; and for each band of z across the Misty and the northern Blue Mountains windows, the
 * lowest ground with patchy and with lasting snow and the share of ground above SHARE_Y that keeps snow. It also saves
 * the ground and snow cover of each view, for before and after pictures. Heights are world y (sea y 63, 6.78 m a block).
 * Places, sites.txt lines, band overrides and sample spacings are authored on the base map and scaled to the running
 * one (SitedSpread.scaled), so sample counts stay the same at any map scale.
 * For the climate table's places it also writes places.txt: at each place's ground, the modelled coldest and warmest
 * month means, how many months sit below freezing, and the heights where patchy and lasting snow begin in that column.
 * A place is a faction spawn on the initial map, or else the column of its biome nearest the biome's middle.
 */
public class SnowCensusTests {
    private static final Pattern SITE = Pattern.compile("^\\s*(\\S+)\\s+(-?\\d+)\\s+(-?\\d+)\\s*$");
    private static final int SUMMIT_SEARCH = 160;   // blocks round a site searched for its highest ground
    private static final int SUMMIT_STEP = 8;
    private static final int SHARE_Y = 450;
    private static final double METRES_PER_BLOCK = 6.78;
    private static final int SEA_Y = 63;
    // the climate table's places: name, then "spawn" and initial-map x z, or "biome" and the biome it stands for
    private static final String[][] PLACES = {
            {"hobbiton", "spawn", "933", "900"}, {"bree_land", "biome", "old_arthedain"}, {"old_forest", "biome", "the_old_forest"},
            {"barrow_downs", "biome", "barrow_downs"}, {"grey_havens", "biome", "lindon_shores"}, {"lindon", "biome", "lindon"}, {"ered_luin", "biome", "blue_mountains"},
            {"lone_lands", "biome", "old_rhudaur"}, {"rivendell", "biome", "high_moor_vale"}, {"eregion", "biome", "eregion"},
            {"dunland", "biome", "dunland"}, {"minhiriath", "biome", "minhiriath"}, {"angmar", "biome", "old_angmar"},
            {"forodwaith", "biome", "forodwaith"}, {"caradhras", "biome", "caradhras"}, {"high_pass_goblin_town", "spawn", "1583", "869"},
            {"gundabad", "spawn", "1595", "640"}, {"grey_mountains", "spawn", "1652", "640"}, {"anduin_vales", "biome", "anduin_vales"},
            {"mirkwood", "biome", "mirkwood"}, {"esgaroth", "spawn", "2007", "757"}, {"erebor_ravenhill", "spawn", "2017", "722"},
            {"iron_hills", "spawn", "2355", "725"}, {"lorien_cerin_amroth", "spawn", "1614", "1215"}, {"fangorn", "biome", "fangorn"},
            {"isengard_orthanc", "spawn", "1402", "1467"}, {"rohan_edoras", "spawn", "1525", "1600"}, {"helms_deep", "spawn", "1470", "1555"},
            {"white_mountains", "biome", "white_mountains"}, {"anorien", "spawn", "1930", "1735"}, {"minas_tirith", "spawn", "1935", "1785"},
            {"ithilien", "spawn", "1975", "1700"}, {"lebennin", "spawn", "1715", "1955"}, {"pelargir", "spawn", "1875", "1960"},
            {"dol_amroth", "spawn", "1500", "1930"}, {"dead_marshes", "biome", "dead_marshes"}, {"gorgoroth", "spawn", "2161", "1717"},
            {"nurn", "spawn", "2345", "1915"}, {"umbar", "biome", "umbar"}, {"harad_desert", "biome", "harad_desert"},
            {"far_harad_woods", "biome", "harad_woods"}, {"khand", "biome", "khand"}, {"rhun", "biome", "rhun"}, {"dorwinion", "biome", "dorwinion"}};
    // the user's mild Elven exceptions, set by their own climate data rather than by latitude
    private static final Set<String> ELVEN_EXCEPTIONS = Set.of("grey_havens", "lindon", "rivendell", "lorien_cerin_amroth");
    // a spawn place that must stand in a biome of its own land: the biome path it must start with
    private static final Map<String, String> SPAWN_BIOME = Map.of("lorien_cerin_amroth", "lothlorien");
    private static final int PLACE_GRID = 512;      // spacing of the running map's biome grid searched for a biome's middle
    private static final int LINE_TOP = 960;         // the world top: the highest a snow line is looked for
    private static final int MONTHS = 12;

    // the Misty and northern Blue Mountains peaks from the lore height table, on the base map
    private static final String[][] PEAKS = {
            {"Caradhras", "48464", "35970"}, {"Celebdil", "48376", "36657"}, {"Fanuidhol", "49197", "36254"},
            {"Gundabad", "50550", "20010"}, {"Methedras", "43878", "47155"}, {"Mount_Gram", "48722", "22593"},
            {"Mount_Rerir", "18018", "18126"}, {"Mount_Dolmed", "17463", "21093"}};
    // the northern Blue Mountains, north of the Gulf of Lhun: x0 x1 z0 z1
    private static final int[] ERED_LUIN_NORTH = {10000, 25000, 6000, 30000};
    // the before/after views: name, centre x, centre z, radius, stride
    private static final Object[][] VIEWS = {{"ered_luin_north", 17700, 19600, 6000, 16}, {"caradhras", 48464, 35970, 3000, 8}};

    @GameTest(maxTicks = 20)
    public void snowCensus(TestContext context) throws IOException {
        // a normal test run passes over it; only a run that asks for it does the work
        if (!Boolean.getBoolean("middleearth.snowCensus")) {
            context.complete();
            return;
        }
        ServerWorld me = context.getWorld().getServer().getWorld(DimensionRegistryME.ME_WORLD_KEY);
        if (me != null) me.getChunk(0, 0);
        else MiddleEarthHeightMap.setSeed(Long.getLong("middleearth.dumpSeed", 0L));
        Path root = Path.of("snow_census").toAbsolutePath();
        Path out = root.resolve(System.getProperty("middleearth.dumpLabel", "census"));
        Files.createDirectories(out);
        List<String> lines = new ArrayList<>();
        lines.add(String.format(Locale.ROOT, "seed %d heightCooling %.4f snowLineTemp %.1f patchySnowTemp %.1f",
                MiddleEarthHeightMap.getSeed(), WeatherConfigME.HEIGHT_COOLING, WeatherConfigME.SNOW_LINE_TEMP, WeatherConfigME.PATCHY_SNOW_TEMP));
        lines.add("# site x z summit_y metres raw_mean snow_mean cover biome");
        for (String[] p : sites(root)) lines.add(site(p[0], SitedSpread.scaled(Integer.parseInt(p[1])), SitedSpread.scaled(Integer.parseInt(p[2]))));
        lines.add("# band window z0 z1 columns lowest_patchy_y lowest_lasting_y share_snow_above_" + SHARE_Y);
        bands(lines, "misty", Integer.getInteger("middleearth.snowCensusX0", 40000), Integer.getInteger("middleearth.snowCensusX1", 56000),
                Integer.getInteger("middleearth.snowCensusZ0", 15000), Integer.getInteger("middleearth.snowCensusZ1", 50000));
        bands(lines, "ered_luin_north", ERED_LUIN_NORTH[0], ERED_LUIN_NORTH[1], ERED_LUIN_NORTH[2], ERED_LUIN_NORTH[3]);
        Files.write(out.resolve("census.txt"), lines);
        Files.write(out.resolve("places.txt"), places());
        for (Object[] v : VIEWS) view(out, (String) v[0], SitedSpread.scaled((Integer) v[1]), SitedSpread.scaled((Integer) v[2]),
                SitedSpread.scaled((Integer) v[3]), SitedSpread.scaled((Integer) v[4]));
        context.complete();
    }

    private static List<String[]> sites(Path root) throws IOException {
        List<String[]> sites = new ArrayList<>(List.of(PEAKS));
        Path extra = root.resolve("sites.txt");
        if (Files.exists(extra))
            for (String line : Files.readAllLines(extra)) {
                Matcher m = SITE.matcher(line);
                if (m.matches()) sites.add(new String[]{m.group(1), m.group(2), m.group(3)});
            }
        return sites;
    }

    private static String site(String name, int x0, int z0) {
        int bx = x0, bz = z0, search = SitedSpread.scaled(SUMMIT_SEARCH), step = SitedSpread.scaled(SUMMIT_STEP);
        float best = Float.NEGATIVE_INFINITY;
        for (int dx = -search; dx <= search; dx += step)
            for (int dz = -search; dz <= search; dz += step) {
                float h = ground(x0 + dx, z0 + dz);
                if (h > best) { best = h; bx = x0 + dx; bz = z0 + dz; }
            }
        MiddleEarthMapRuntime map = MiddleEarthMapRuntime.getInstance();
        RegistryKey<Biome> key = map.getBiome(bx, bz).getBiomeKey();
        float raw = Climate.mean(bx, best, bz);
        float snow = raw + (ClimateData.of(key).snowCorrected() ? Climate.snowBias(bx, bz) : 0);
        return String.format(Locale.ROOT, "%s %d %d %.0f %.0f %.1f %.1f %s %s", name, bx, bz, best,
                (best - SEA_Y) * METRES_PER_BLOCK, raw, snow, coverName(Snowline.at(key, bx, bz, best, angle(bx, bz))), key.getValue().getPath());
    }

    private static List<String> places() {
        List<String> lines = new ArrayList<>();
        lines.add("# place x z ground_y metres jan jul range months_below_0 patchy_y patchy_m lasting_y lasting_m biome source [elven_exception] [biome_mismatch expected]");
        MiddleEarthMapRuntime map = MiddleEarthMapRuntime.getInstance();
        Map<RegistryKey<Biome>, List<int[]>> grid = biomeGrid(map);
        for (String[] p : PLACES) {
            int[] at = "spawn".equals(p[1]) ? spawn(Double.parseDouble(p[2]), Double.parseDouble(p[3])) : middleOf(grid, p[2]);
            if (at == null) {
                lines.add(p[0] + " not found (" + p[2] + ")");
                continue;
            }
            String expected = "biome".equals(p[1]) ? p[2] : SPAWN_BIOME.get(p[0]);
            lines.add(place(map, p[0], at[0], at[1], p[1]) + (ELVEN_EXCEPTIONS.contains(p[0]) ? " elven_exception" : "") + check(map, at, expected));
        }
        TerrainDumpTests.dropRegions(map);
        return lines;
    }

    // a place standing in the wrong biome is flagged on its own line, so the sheet never compares it as if it were right
    private static String check(MiddleEarthMapRuntime map, int[] at, String expected) {
        if (expected == null) return "";
        String found = map.getBiome(at[0], at[1]).getBiomeKey().getValue().getPath();
        return found.startsWith(expected) ? "" : " biome_mismatch " + expected;
    }

    private static int[] spawn(double mapX, double mapZ) {
        Vector2d world = MiddleEarthMapUtils.getInstance().getWorldCoordinateFromInitialMap(mapX, mapZ);
        return new int[]{(int) world.x, (int) world.y};
    }

    // every biome's columns on one coarse grid over the whole running map, read once for all the biome places
    private static Map<RegistryKey<Biome>, List<int[]>> biomeGrid(MiddleEarthMapRuntime map) {
        Map<RegistryKey<Biome>, List<int[]>> grid = new HashMap<>();
        int step = SitedSpread.scaled(PLACE_GRID);
        for (int x = step / 2; x < MiddleEarthMapConfigs.FULL_MAP_SIZE; x += step)
            for (int z = step / 2; z < MiddleEarthMapConfigs.FULL_MAP_SIZE; z += step) {
                var here = map.getBiome(x, z);
                if (here != null && here.getBiomeKey() != null) grid.computeIfAbsent(here.getBiomeKey(), k -> new ArrayList<>()).add(new int[]{x, z});
            }
        return grid;
    }

    // the biome's grid column nearest the mean of all its grid columns, or null if the grid never meets it
    private static int[] middleOf(Map<RegistryKey<Biome>, List<int[]>> grid, String biome) {
        List<int[]> hits = grid.getOrDefault(RegistryKey.of(RegistryKeys.BIOME, Identifier.of(MiddleEarth.MOD_ID, biome)), List.of());
        if (hits.isEmpty()) return null;
        double mx = hits.stream().mapToInt(h -> h[0]).average().orElse(0), mz = hits.stream().mapToInt(h -> h[1]).average().orElse(0);
        int[] best = hits.getFirst();
        for (int[] h : hits) if (sq(h[0] - mx, h[1] - mz) < sq(best[0] - mx, best[1] - mz)) best = h;
        return best;
    }

    private static double sq(double dx, double dz) {
        return dx * dx + dz * dz;
    }

    private static String place(MiddleEarthMapRuntime map, String name, int x, int z, String source) {
        RegistryKey<Biome> key = map.getBiome(x, z).getBiomeKey();
        float y = ground(x, z), mean = Climate.mean(x, y, z), swing = Climate.swing(x, z);
        int below = 0;
        // a cosine year from the coldest month: month m sits swing * cos(2 pi m / 12) under the mean
        for (int m = 0; m < MONTHS; m++) if (mean - swing * Math.cos(2 * Math.PI * m / MONTHS) < 0) below++;
        int patchy = firstHeight(key, x, z, y, true), lasting = firstHeight(key, x, z, y, false);
        return String.format(Locale.ROOT, "%s %d %d %.0f %.0f %.1f %.1f %.1f %d %s %s %s %s %s %s", name, x, z, y, (y - SEA_Y) * METRES_PER_BLOCK,
                mean - swing, mean + swing, 2 * swing, below, orNone(patchy), metres(patchy), orNone(lasting), metres(lasting), key.getValue().getPath(), source);
    }

    // the lowest height from this ground up, in this column's own climate and biome, where patchy (or lasting) snow lies
    private static int firstHeight(RegistryKey<Biome> key, int x, int z, float ground, boolean patchy) {
        for (int y = Math.max(SEA_Y, (int) ground); y <= LINE_TOP; y += 2)
            if (patchy ? Snowline.patchy(key, x, z, y) : Snowline.lasting(key, x, z, y)) return y;
        return Snowline.NONE;
    }

    private static String metres(int y) {
        return y == Snowline.NONE ? "-" : String.format(Locale.ROOT, "%.0f", (y - SEA_Y) * METRES_PER_BLOCK);
    }

    private static void bands(List<String> lines, String window, int baseX0, int baseX1, int baseZ0, int baseZ1) {
        int x0 = SitedSpread.scaled(baseX0), x1 = SitedSpread.scaled(baseX1), z0 = SitedSpread.scaled(baseZ0), z1 = SitedSpread.scaled(baseZ1);
        int stride = SitedSpread.scaled(Integer.getInteger("middleearth.snowCensusStride", 32)), band = SitedSpread.scaled(Integer.getInteger("middleearth.snowCensusBand", 1000));
        int minY = Integer.getInteger("middleearth.snowCensusMinY", 250);
        MiddleEarthMapRuntime map = MiddleEarthMapRuntime.getInstance();
        for (int bz = z0; bz < z1; bz += band) {
            int zStart = bz, zEnd = Math.min(z1, bz + band);
            int rows = (zEnd - zStart + stride - 1) / stride;
            int[][] row = new int[rows][];
            IntStream.range(0, rows).parallel().forEach(j -> row[j] = scanRow(map, x0, x1, zStart + j * stride, stride, minY));
            int columns = 0, patchy = Integer.MAX_VALUE, lasting = Integer.MAX_VALUE, high = 0, highSnow = 0;
            for (int[] r : row) {
                columns += r[0];
                patchy = Math.min(patchy, r[1]);
                lasting = Math.min(lasting, r[2]);
                high += r[3];
                highSnow += r[4];
            }
            lines.add(String.format(Locale.ROOT, "band %s %d %d %d %s %s %s", window, zStart, zEnd, columns, orNone(patchy), orNone(lasting),
                    high == 0 ? "-" : String.format(Locale.ROOT, "%.2f", highSnow / (double) high)));
            TerrainDumpTests.dropRegions(map);
        }
    }

    // a square of ground for the before/after pictures: <name>.f32 heights and <name>.u8 Snowline cover codes, row by
    // row from the north-west corner, little-endian, with the size and placing in <name>.txt
    private static void view(Path out, String name, int cx, int cz, int radius, int stride) throws IOException {
        int size = 2 * radius / stride;
        MiddleEarthMapRuntime map = MiddleEarthMapRuntime.getInstance();
        ByteBuffer heights = ByteBuffer.allocate(size * size * Float.BYTES).order(ByteOrder.LITTLE_ENDIAN);
        byte[] cover = new byte[size * size];
        IntStream.range(0, size).parallel().forEach(j -> {
            int z = cz - radius + j * stride;
            for (int i = 0; i < size; i++) {
                int x = cx - radius + i * stride;
                float y = ground(x, z);
                heights.putFloat((j * size + i) * Float.BYTES, y);
                cover[j * size + i] = (byte) Snowline.at(map.getBiome(x, z).getBiomeKey(), x, z, y, angle(x, z));
            }
        });
        TerrainDumpTests.dropRegions(map);
        Files.write(out.resolve(name + ".f32"), heights.array());
        Files.write(out.resolve(name + ".u8"), cover);
        Files.write(out.resolve(name + ".txt"), List.of(String.format(Locale.ROOT, "size %d stride %d x0 %d z0 %d codes snow %d ledge %d snowy_grass %d warm %d",
                size, stride, cx - radius, cz - radius, Snowline.SNOW, Snowline.LEDGE, Snowline.SNOWY_GRASS, Snowline.WARM)));
    }

    // {mountain columns, lowest patchy y, lowest lasting y, columns above SHARE_Y, of those with snow}
    private static int[] scanRow(MiddleEarthMapRuntime map, int x0, int x1, int z, int stride, int minY) {
        int[] r = {0, Integer.MAX_VALUE, Integer.MAX_VALUE, 0, 0};
        for (int x = x0; x < x1; x += stride) {
            float y = ground(x, z);
            if (y < minY) continue;
            RegistryKey<Biome> key = map.getBiome(x, z).getBiomeKey();
            r[0]++;
            int iy = Math.round(y);
            if (Snowline.patchy(key, x, z, y)) r[1] = Math.min(r[1], iy);
            if (Snowline.lasting(key, x, z, y)) r[2] = Math.min(r[2], iy);
            if (y >= SHARE_Y) {
                r[3]++;
                int cover = Snowline.at(key, x, z, y, angle(x, z));
                if (cover == Snowline.SNOW || cover == Snowline.LEDGE || cover == Snowline.SNOWY_GRASS) r[4]++;
            }
        }
        return r;
    }

    private static float ground(int x, int z) {
        return MiddleEarthChunkGenerator.DIRT_HEIGHT + MiddleEarthHeightMap.getHeight(x, z);
    }

    // slope in degrees from the heights a block either side, close to what the surface pass reads
    private static float angle(int x, int z) {
        double gx = (ground(x + 1, z) - ground(x - 1, z)) / 2, gz = (ground(x, z + 1) - ground(x, z - 1)) / 2;
        return (float) Math.toDegrees(Math.atan(Math.sqrt(gx * gx + gz * gz)));
    }

    private static String orNone(int y) {
        return y == Integer.MAX_VALUE ? "-" : Integer.toString(y);
    }

    private static String coverName(int cover) {
        return switch (cover) {
            case Snowline.SNOW -> "snow";
            case Snowline.LEDGE -> "ledge";
            case Snowline.SNOWY_GRASS -> "snowy_grass";
            case Snowline.WARM -> "warm";
            default -> "bare";
        };
    }
}

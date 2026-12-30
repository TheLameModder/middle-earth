package net.sevenstars.middleearth.features.generation.biomes.surface;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;
import net.minecraft.util.InvalidIdentifierException;
import net.minecraft.world.biome.Biome;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Lakes of the lore that keep a biome of their own where the map paints plain pond: inside a lake's box, every column
 * the biome source makes a pond takes the lake's biome instead. Heights and water follow the map colour as before, and
 * the ground is built from the map's own biome, so the dry shelf round the water matches the land about it. A lake may
 * also ask for a shore: a graded shelf round its water out to a reach, and outlet steps of its own height, with the
 * dry ground beside them held up to their water within the shore's box.
 * <p>
 * Read once from data/middle-earth/worldgen/lore_lakes.json and never changed after, so worker threads share it freely.
 */
public final class LoreLakes {
    private static final Logger LOGGER = LoggerFactory.getLogger("middle-earth/worldgen");
    private static final String FILE = "/data/middle-earth/worldgen/lore_lakes.json";

    /** A lake's shore, or null for none: shelf reach in blocks out from the water, outlet step height, and its box. */
    public record Shore(float shelf, float fallStep, int minX, int minZ, int maxX, int maxZ) {
        public boolean holds(int x, int z) {
            return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
        }
    }

    public record Lake(String name, RegistryKey<Biome> from, RegistryKey<Biome> biome, int minX, int minZ, int maxX, int maxZ, Shore shore) {
        public boolean holds(int x, int z) {
            return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
        }
    }

    private static final Lake[] LAKES = read();

    private LoreLakes() {
    }

    /** the surface biome a column gets: its lake's own where it lies in one and would be that lake's pond */
    public static RegistryKey<Biome> surface(RegistryKey<Biome> key, int x, int z) {
        for (Lake lake : LAKES) {
            if (lake.from.equals(key) && lake.holds(x, z)) return lake.biome;
        }
        return key;
    }

    /** whether this biome is a lore lake's own */
    public static boolean isLake(RegistryKey<Biome> key) {
        for (Lake lake : LAKES) {
            if (lake.biome.equals(key)) return true;
        }
        return false;
    }

    public static List<Lake> lakes() {
        return List.of(LAKES);
    }

    /** the lake whose shore box holds a column, or null */
    public static Lake shoreAt(int x, int z) {
        for (Lake lake : LAKES) {
            if (lake.shore != null && lake.shore.holds(x, z)) return lake;
        }
        return null;
    }

    /** how far a lake's outlet may step down at once, for the lake whose shore box holds a point; fallback elsewhere */
    public static float fallStep(int x, int z, float fallback) {
        Lake lake = shoreAt(x, z);
        return lake == null ? fallback : lake.shore.fallStep;
    }

    private static Lake[] read() {
        try (InputStream in = LoreLakes.class.getResourceAsStream(FILE)) {
            if (in == null) {
                LOGGER.warn("No {}, every lake keeps the map's pond biome", FILE);
                return new Lake[0];
            }
            List<Lake> out = new ArrayList<>();
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (JsonElement e : root.getAsJsonArray("lakes")) out.add(lake(e.getAsJsonObject()));
            return out.toArray(new Lake[0]);
        } catch (IOException | JsonParseException | IllegalStateException | UnsupportedOperationException | IndexOutOfBoundsException
                | InvalidIdentifierException e) {
            LOGGER.error("Could not read {}, every lake keeps the map's pond biome", FILE, e);
            return new Lake[0];
        }
    }

    private static Lake lake(JsonObject o) {
        JsonArray min = need(o, "min").getAsJsonArray(), max = need(o, "max").getAsJsonArray();
        return new Lake(need(o, "name").getAsString(), biome(need(o, "from").getAsString()), biome(need(o, "biome").getAsString()),
                min.get(0).getAsInt(), min.get(1).getAsInt(), max.get(0).getAsInt(), max.get(1).getAsInt(),
                o.has("shore") ? shore(o.getAsJsonObject("shore")) : null);
    }

    private static Shore shore(JsonObject o) {
        JsonArray min = need(o, "min").getAsJsonArray(), max = need(o, "max").getAsJsonArray();
        float shelf = need(o, "shelf").getAsFloat(), fall = need(o, "fall_step").getAsFloat();
        if (shelf < 0 || fall <= 0) throw new JsonParseException("a shore needs a shelf of 0 or more and a fall step over 0");
        return new Shore(shelf, fall, min.get(0).getAsInt(), min.get(1).getAsInt(), max.get(0).getAsInt(), max.get(1).getAsInt());
    }

    private static JsonElement need(JsonObject o, String key) {
        if (!o.has(key)) throw new JsonParseException("a lake needs \"" + key + "\"");
        return o.get(key);
    }

    private static RegistryKey<Biome> biome(String id) {
        return RegistryKey.of(RegistryKeys.BIOME, Identifier.of(id));
    }
}

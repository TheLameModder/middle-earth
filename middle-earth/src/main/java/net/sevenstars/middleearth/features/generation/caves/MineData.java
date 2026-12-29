package net.sevenstars.middleearth.features.generation.caves;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.resource.SynchronousResourceReloader;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;

/**
 * The mines grown under structures, read from the key "middle-earth:mine" in their worldgen/structure JSON, which
 * vanilla's structure codec skips. The whole table is swapped in on each data reload; worldgen threads only read the
 * published, immutable map. A structure whose mine doesn't decode is logged and gets no mine.
 * <p>
 * A /reload swaps this table but not the worldgen registries, so the structures themselves keep what they were
 * loaded with; changing a mine's numbers that way is for development only.
 */
public final class MineData {
    private static final String KEY = MiddleEarth.MOD_ID + ":mine";
    private static final String FOLDER = "worldgen/structure";
    private static final String SUFFIX = ".json";

    private static volatile Map<Identifier, LongbeardMine.Tier> tiers = Map.of();

    private MineData() {
    }

    static void register() {
        ResourceLoader.get(ResourceType.SERVER_DATA).registerReloader(MiddleEarth.id("mine_data"), (SynchronousResourceReloader) MineData::load);
    }

    /** the mine under the structure, or null for one without */
    @Nullable
    public static LongbeardMine.Tier tier(Identifier structure) {
        return tiers.get(structure);
    }

    private static void load(ResourceManager manager) {
        Map<Identifier, LongbeardMine.Tier> loaded = new HashMap<>();
        for (Map.Entry<Identifier, Resource> file : manager.findResources(FOLDER, id -> id.getPath().endsWith(SUFFIX)).entrySet()) {
            Identifier path = file.getKey();
            String name = path.getPath().substring(FOLDER.length() + 1, path.getPath().length() - SUFFIX.length());
            try (Reader reader = file.getValue().getReader()) {
                JsonElement parsed = JsonParser.parseReader(reader);
                if (!parsed.isJsonObject() || !parsed.getAsJsonObject().has(KEY)) continue;
                DataResult<LongbeardMine.Tier> tier = LongbeardMine.Tier.CODEC.parse(JsonOps.INSTANCE, parsed.getAsJsonObject().get(KEY));
                tier.error().ifPresent(error -> MiddleEarth.LOGGER.logError("Bad mine in structure " + path + ": " + error.message()));
                tier.result().ifPresent(decoded -> loaded.put(Identifier.of(path.getNamespace(), name), decoded));
            } catch (IOException | JsonParseException exception) {
                MiddleEarth.LOGGER.logError("Couldn't read the mine of structure " + path + ": " + exception.getMessage());
            }
        }
        tiers = Map.copyOf(loaded);
    }
}

package net.sevenstars.middleearth.features.wildlife;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.Registries;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.resource.SynchronousResourceReloader;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.npcs.NpcEntity;
import net.sevenstars.middleearth.features.npcs.classes.NpcClass;
import net.sevenstars.middleearth.resources.datas.common.RaceType;
import net.sevenstars.middleearth.resources.datas.races.Race;
import net.sevenstars.middleearth.resources.datas.races.RaceLookup;
import net.sevenstars.middleearth.utils.PlayerUtil;

import java.io.IOException;
import java.io.Reader;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Which peoples may ride a race-bound mount, read from data/<namespace>/mount_riders/<mount>.json, named after the
 * mount's entity id: {"races": ["hobbit", "dwarf"]}. Race names are RaceType names. An unknown name is warned about
 * and skipped. A mount with no file, an unreadable file or no valid races keeps the list its own code gives, so a
 * broken pack never leaves a mount that nobody can ride. Read on the server only; riding is decided there.
 */
public final class MountRiders {
    private static final String FOLDER = "mount_riders";
    private static final String RACES_KEY = "races";

    private static volatile Map<Identifier, List<RaceType>> riders = Map.of();

    private MountRiders() {}

    public static void register() {
        ResourceLoader.get(ResourceType.SERVER_DATA).registerReloader(MiddleEarth.id(FOLDER),
                (SynchronousResourceReloader) MountRiders::load);
    }

    private static void load(ResourceManager manager) {
        Map<Identifier, List<RaceType>> loaded = new HashMap<>();
        for (Map.Entry<Identifier, Resource> file : manager.findResources(FOLDER, id -> id.getPath().endsWith(".json")).entrySet()) {
            Identifier path = file.getKey();
            String name = path.getPath().substring(FOLDER.length() + 1, path.getPath().length() - ".json".length());
            List<RaceType> races = read(path, file.getValue());
            if (!races.isEmpty()) loaded.put(Identifier.of(path.getNamespace(), name), races);
        }
        riders = Map.copyOf(loaded);
    }

    private static List<RaceType> read(Identifier path, Resource resource) {
        try (Reader reader = resource.getReader()) {
            return parse(path, reader);
        } catch (IOException exception) {
            MiddleEarth.LOGGER.logWarn("Couldn't read mount riders file " + path + "; the mount keeps its built-in riders: " + exception);
            return List.of();
        }
    }

    /** The valid races in one file, or an empty list (meaning: keep the built-in riders) when there are none. */
    public static List<RaceType> parse(Identifier path, Reader reader) {
        try {
            JsonElement json = JsonParser.parseReader(reader);
            if (!json.isJsonObject() || !json.getAsJsonObject().has(RACES_KEY) || !json.getAsJsonObject().get(RACES_KEY).isJsonArray()) {
                MiddleEarth.LOGGER.logWarn("Mount riders file " + path + " has no \"races\" list; the mount keeps its built-in riders");
                return List.of();
            }
            List<RaceType> races = parseRaces(path, json.getAsJsonObject().getAsJsonArray(RACES_KEY));
            if (races.isEmpty()) MiddleEarth.LOGGER.logWarn("Mount riders file " + path + " names no known race; the mount keeps its built-in riders");
            return races;
        } catch (JsonParseException | IllegalStateException exception) {
            MiddleEarth.LOGGER.logWarn("Couldn't read mount riders file " + path + "; the mount keeps its built-in riders: " + exception);
            return List.of();
        }
    }

    private static List<RaceType> parseRaces(Identifier path, JsonArray names) {
        Set<RaceType> races = EnumSet.noneOf(RaceType.class);
        for (JsonElement element : names) {
            RaceType race = raceNamed(element);
            if (race == null) MiddleEarth.LOGGER.logWarn("Mount riders file " + path + " names an unknown race " + element + "; skipped");
            else races.add(race);
        }
        return List.copyOf(races);
    }

    private static RaceType raceNamed(JsonElement element) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) return null;
        try {
            RaceType race = RaceType.valueOf(element.getAsString().toUpperCase(Locale.ROOT));
            return race == RaceType.NONE ? null : race;
        } catch (IllegalArgumentException unknown) {
            return null;
        }
    }

    /** The peoples allowed on this mount: its data file if it has a valid one, otherwise its built-in list. */
    public static List<RaceType> racesFor(EntityType<?> mount, List<RaceType> builtIn) {
        return riders.getOrDefault(Registries.ENTITY_TYPE.getId(mount), builtIn);
    }

    /** Creative players always fit; anyone else needs one of the mount's races. */
    public static boolean fits(EntityType<?> mount, List<RaceType> builtIn, PlayerEntity player) {
        return player.isCreative() || PlayerUtil.isOfRace(player, racesFor(mount, builtIn));
    }

    public static boolean fits(EntityType<?> mount, List<RaceType> builtIn, NpcEntity npc) {
        NpcClass npcClass = npc.getNpcClass();
        if (npcClass == null || npcClass.getRace() == null) return false;
        Race race = RaceLookup.getRace(npc.getEntityWorld(), npcClass.getRace());
        return race != null && racesFor(mount, builtIn).contains(race.getRaceType());
    }
}

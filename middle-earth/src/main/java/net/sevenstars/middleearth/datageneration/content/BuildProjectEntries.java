package net.sevenstars.middleearth.datageneration.content;

import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.world.structure.build.BuildProject;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The rooms a Longbeard settlement can build into one of its alcoves, and from which stage on. */
public final class BuildProjectEntries {
    private static final String LONGBEARDS = "longbeards/";
    private static final List<Identifier> ALCOVES = List.of(room("alcove_stores"), room("alcove_tools"), room("alcove_shrine"));
    private static final Identifier HALL = MiddleEarth.id("longbeards_hall");
    private static final Identifier HOLD = MiddleEarth.id("longbeards_hold");
    private static final Identifier DEEP = MiddleEarth.id("longbeards_deep");
    private static final Identifier PROCESSORS = MiddleEarth.id("longbeards_regional");

    private BuildProjectEntries() {}

    public static Map<Identifier, BuildProject> entries() {
        Map<Identifier, BuildProject> entries = new LinkedHashMap<>();
        add(entries, "brewhouse", "brewery", "hall", List.of(HALL, HOLD, DEEP));
        add(entries, "great_forge", "great_forge", "hold", List.of(HOLD, DEEP));
        add(entries, "arms_forge", "arms_forge", "hall", List.of(HALL, HOLD, DEEP));
        add(entries, "stockroom_food_fuel", "provision_store", "delving", List.of(HALL, HOLD, DEEP));
        add(entries, "stockroom_materials", "storage_room", "hall", List.of(HALL, HOLD, DEEP));
        return entries;
    }

    // The project is named after the room it gives the settlement
    private static void add(Map<Identifier, BuildProject> entries, String room, String template, String firstStage, List<Identifier> structures) {
        entries.put(MiddleEarth.id(LONGBEARDS + room), new BuildProject(room(template), ALCOVES, structures, firstStage, room, PROCESSORS));
    }

    private static Identifier room(String name) {
        return MiddleEarth.id(LONGBEARDS + "rooms/" + name);
    }
}

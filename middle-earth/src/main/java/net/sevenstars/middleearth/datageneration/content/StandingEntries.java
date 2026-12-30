package net.sevenstars.middleearth.datageneration.content;

import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.world.standing.FactionStanding;
import net.sevenstars.middleearth.features.world.standing.StandingRules;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Standing data: the starting table (standing_rules/default) and each faction's openness to races where it differs
 * from "a race the faction takes in is open, any other closed".
 */
public final class StandingEntries {
    private StandingEntries() {}

    public static Map<Identifier, StandingRules> rules() {
        return Map.of(StandingRules.DEFAULT_ID, StandingRules.DEFAULT);
    }

    public static Map<Identifier, FactionStanding> factions() {
        Map<Identifier, FactionStanding> entries = new LinkedHashMap<>();
        // No law and no dealings with anyone
        entries.put(MiddleEarth.id("wild_goblins"), new FactionStanding(MiddleEarth.id("wild_goblins"),
                Optional.of(FactionStanding.Access.SEALED), Map.of()));
        return entries;
    }
}

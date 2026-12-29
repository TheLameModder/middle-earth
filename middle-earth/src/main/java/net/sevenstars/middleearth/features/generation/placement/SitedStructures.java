package net.sevenstars.middleearth.features.generation.placement;

import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.sevenstars.middleearth.MiddleEarth;

// Structures placed on an authored spot of the map: the sited_spread placement and the sited_jigsaw structure type
public final class SitedStructures {
    private SitedStructures() {
    }

    public static void register() {
        Registry.register(Registries.STRUCTURE_PLACEMENT, MiddleEarth.id("sited_spread"), SitedSpread.TYPE);
        Registry.register(Registries.STRUCTURE_TYPE, MiddleEarth.id("sited_jigsaw"), SitedJigsaw.TYPE);
    }
}

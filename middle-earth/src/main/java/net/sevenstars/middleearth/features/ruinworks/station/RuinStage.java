package net.sevenstars.middleearth.features.ruinworks.station;

import net.minecraft.util.StringIdentifiable;

/** How far a ruined station has been mended: as found, then patched. The last repair swaps in the working station. */
public enum RuinStage implements StringIdentifiable {
    CRACKED("cracked"),
    PATCHED("patched");

    private final String name;

    RuinStage(String name) {
        this.name = name;
    }

    @Override
    public String asString() {
        return name;
    }
}

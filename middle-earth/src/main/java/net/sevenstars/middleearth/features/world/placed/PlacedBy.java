package net.sevenstars.middleearth.features.world.placed;

/** Who put a block there, for the NPC work that must leave it alone. */
public enum PlacedBy {
    /** A player, by hand, dispenser or command. */
    PLAYER,
    /** A settlement's Builder, for one of its projects. */
    SETTLEMENT;

    static final PlacedBy[] VALUES = values();
}

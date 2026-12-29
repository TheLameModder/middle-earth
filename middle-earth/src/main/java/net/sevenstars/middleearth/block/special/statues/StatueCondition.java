package net.sevenstars.middleearth.block.special.statues;

import net.minecraft.util.StringIdentifiable;

/**
 * How far a statue has been worn down, one chisel stroke at a time: whole, then cracked, then beheaded (ruined),
 * then snapped at the waist (broken). Only the broken stump is a single block tall.
 */
public enum StatueCondition implements StringIdentifiable {
    INTACT("intact"),
    CRACKED("cracked"),
    RUINED("ruined"),
    BROKEN("broken");

    private final String name;

    StatueCondition(String name) {
        this.name = name;
    }

    /** The condition one more chisel stroke leaves, or this one when the statue can't be worn down further. */
    public StatueCondition next() {
        return this == BROKEN ? BROKEN : values()[ordinal() + 1];
    }

    public boolean isLast() {
        return this == BROKEN;
    }

    public boolean hasUpperHalf() {
        return this != BROKEN;
    }

    @Override
    public String asString() {
        return name;
    }
}

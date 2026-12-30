package net.sevenstars.middleearth.features.world.standing;

/**
 * The seven standing tiers, from -2500 to +2500 and mirrored. Each tier owns the boundary further from zero, so +250
 * is Friendly and -250 is Wary, and Neutral is the open range between them. {@link #highest} is the largest value that
 * still reads as the tier, used as a ceiling.
 */
public enum StandingTier {
    HATED(-1500),
    HOSTILE(-750),
    WARY(-250),
    NEUTRAL(249),
    FRIENDLY(749),
    TRUSTED(1499),
    SWORN(2500);

    public static final int MAX = 2500;
    public static final int MIN = -MAX;

    private static final StandingTier[] VALUES = values();

    private final int highest;

    StandingTier(int highest) {
        this.highest = highest;
    }

    public int highest() {
        return highest;
    }

    public static StandingTier of(double value) {
        if (value >= 1500) return SWORN;
        if (value >= 750) return TRUSTED;
        if (value >= 250) return FRIENDLY;
        if (value > -250) return NEUTRAL;
        if (value > -750) return WARY;
        if (value > -1500) return HOSTILE;
        return HATED;
    }

    public static StandingTier byIndex(int index) {
        return VALUES[Math.clamp(index, 0, VALUES.length - 1)];
    }
}

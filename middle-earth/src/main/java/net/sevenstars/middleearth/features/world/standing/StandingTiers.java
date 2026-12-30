package net.sevenstars.middleearth.features.world.standing;

/**
 * The pure maths of standing, with no game state: the shown value of a layer, how a change moves what was earned, the
 * blend of the three layers, and the price factor.
 * <p>
 * A layer shows its start plus what was earned, kept between -2500 and its row's ceiling. A gain is multiplied by the
 * row's gain and stops at the ceiling; a loss is multiplied by the layer's current tier and stops at -2500. Either
 * way the result is stored relative to the shown value, so nothing banks beyond the limits.
 */
public final class StandingTiers {
    public static final int FAMILIARITY_MAX = 100;

    private static final double STRANGER_SETTLEMENT = 0.6;
    private static final double STRANGER_FACTION = 0.4;
    private static final double KNOWN_PERSONAL = 0.5;
    private static final double KNOWN_SETTLEMENT = 0.3;
    private static final double KNOWN_FACTION = 0.2;

    private static final double TRUSTED_LOSS = 1.5;
    private static final double SWORN_LOSS = 2.0;

    private static final double WARY_FLOOR = -750;
    private static final double NEUTRAL_LOW = -250;
    private static final double NEUTRAL_HIGH = 250;
    private static final double SWORN_START = 1500;
    private static final double DEAREST = 1.10;
    private static final double CHEAPEST = 0.90;

    private StandingTiers() {}

    public static int shown(int start, int earned, StandingRules.Row row) {
        long value = (long) start + earned;
        return (int) Math.clamp(value, StandingTier.MIN, row.ceiling());
    }

    /** What is earned after a change of amount (before multipliers) to a layer. */
    public static int change(int start, int earned, int amount, StandingRules.Row row) {
        int shown = shown(start, earned, row);
        if (amount > 0) {
            if (row.gain() <= 0)
                return earned;
            int gained = (int) Math.round(amount * row.gain());
            return Math.min(shown + gained, row.ceiling()) - start;
        }
        if (amount < 0) {
            int lost = (int) Math.round(amount * lossScale(StandingTier.of(shown)));
            return Math.max(shown + lost, StandingTier.MIN) - start;
        }
        return earned;
    }

    public static double lossScale(StandingTier tier) {
        return switch (tier) {
            case SWORN -> SWORN_LOSS;
            case TRUSTED -> TRUSTED_LOSS;
            default -> 1.0;
        };
    }

    /**
     * One NPC's view of you. Familiarity 0 to 100 moves the weights from a stranger's 0/60/40 to 50/30/20
     * (personal, settlement, faction); with no settlement its share goes to the faction.
     */
    public static double blend(double familiarity, double personal, double settlement, double faction, boolean hasSettlement) {
        double f = Math.clamp(familiarity / FAMILIARITY_MAX, 0.0, 1.0);
        double wPersonal = KNOWN_PERSONAL * f;
        double wSettlement = STRANGER_SETTLEMENT + (KNOWN_SETTLEMENT - STRANGER_SETTLEMENT) * f;
        double wFaction = STRANGER_FACTION + (KNOWN_FACTION - STRANGER_FACTION) * f;
        if (!hasSettlement) {
            wFaction += wSettlement;
            wSettlement = 0;
        }
        return wPersonal * personal + wSettlement * settlement + wFaction * faction;
    }

    /** 1.10 at -750 and below down to 1.00 at -250, flat through Neutral, then down to 0.90 at +1500 and flat after. */
    public static double priceFactor(double standing) {
        if (standing <= WARY_FLOOR)
            return DEAREST;
        if (standing < NEUTRAL_LOW)
            return 1.0 + (DEAREST - 1.0) * (NEUTRAL_LOW - standing) / (NEUTRAL_LOW - WARY_FLOOR);
        if (standing <= NEUTRAL_HIGH)
            return 1.0;
        if (standing < SWORN_START)
            return 1.0 - (1.0 - CHEAPEST) * (standing - NEUTRAL_HIGH) / (SWORN_START - NEUTRAL_HIGH);
        return CHEAPEST;
    }
}

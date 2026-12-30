package net.sevenstars.middleearth.features.world.standing;

import net.sevenstars.middleearth.features.npcs.relations.Relation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The standing maths: tier boundaries, the starting rows, the blend, ceilings, loss scaling and the price factor.
 */
class StandingTiersTest {
    private static final StandingRules RULES = StandingRules.DEFAULT;
    private static final double[] FAMILIARITY = {0, 50, 100};
    private static final double EPSILON = 1e-9;

    @Test
    void eachBoundaryBelongsToTheTierFurtherFromZero() {
        assertEquals(StandingTier.FRIENDLY, StandingTier.of(250));
        assertEquals(StandingTier.TRUSTED, StandingTier.of(750));
        assertEquals(StandingTier.SWORN, StandingTier.of(1500));
        assertEquals(StandingTier.WARY, StandingTier.of(-250));
        assertEquals(StandingTier.HOSTILE, StandingTier.of(-750));
        assertEquals(StandingTier.HATED, StandingTier.of(-1500));
        assertEquals(StandingTier.NEUTRAL, StandingTier.of(249));
        assertEquals(StandingTier.NEUTRAL, StandingTier.of(-249));
        assertEquals(StandingTier.SWORN, StandingTier.of(2500));
        assertEquals(StandingTier.HATED, StandingTier.of(-2500));
    }

    @Test
    void eachCeilingStillReadsAsItsOwnTier() {
        for (StandingTier tier : StandingTier.values())
            assertEquals(tier, StandingTier.of(tier.highest()), tier.name());
        assertEquals(749, StandingTier.FRIENDLY.highest());
        assertEquals(1499, StandingTier.TRUSTED.highest());
        assertEquals(-250, StandingTier.WARY.highest());
    }

    @Test
    void theStartingTableMatchesThePlan() {
        assertRow(RULES.own(), 500, 1.5, StandingTier.SWORN);
        assertRow(RULES.ally(), 400, 1.25, StandingTier.SWORN);
        assertRow(RULES.friendly(), 300, 1.1, StandingTier.TRUSTED);
        assertRow(RULES.neutral(), 0, 1.0, StandingTier.TRUSTED);
        assertRow(RULES.enemyOpen(), -1125, 0.5, StandingTier.FRIENDLY);
        assertRow(RULES.enemyClosed(), -1125, 0.25, StandingTier.WARY);
        assertRow(RULES.sealed(), -2000, 0, StandingTier.HATED);
    }

    @Test
    void aFreshBlendLandsInEachRowsStartTierAtAnyFamiliarity() {
        for (StandingRules.Kind kind : StandingRules.Kind.values()) {
            StandingRules.Row row = RULES.row(kind);
            int shown = StandingTiers.shown(row.start(), 0, row);
            StandingTier expected = StandingTier.of(row.start());
            for (double familiarity : FAMILIARITY) {
                for (boolean settlement : new boolean[]{true, false}) {
                    double blend = StandingTiers.blend(familiarity, shown, shown, shown, settlement);
                    assertEquals(expected, StandingTier.of(blend), kind + " at " + familiarity + ", settlement " + settlement);
                }
            }
        }
    }

    @Test
    void freshFriendlyAndAlliedFactionsAreFriendsAndEnemiesStayEnemies() {
        for (StandingRules.Kind kind : new StandingRules.Kind[]{StandingRules.Kind.FRIENDLY, StandingRules.Kind.ALLY, StandingRules.Kind.OWN})
            assertEquals(Relation.FRIEND, freshRelation(kind), kind.name());
        assertEquals(Relation.NEUTRAL, freshRelation(StandingRules.Kind.NEUTRAL));
        assertEquals(Relation.ENEMY, freshRelation(StandingRules.Kind.ENEMY_OPEN));
        assertEquals(Relation.ENEMY, freshRelation(StandingRules.Kind.ENEMY_CLOSED));
        assertEquals(Relation.ENEMY, freshRelation(StandingRules.Kind.SEALED));
    }

    @Test
    void blendWeightsMoveFromStrangerToFullFamiliarity() {
        assertEquals(0.6 * 100 + 0.4 * 200, StandingTiers.blend(0, 1000, 100, 200, true), EPSILON);
        assertEquals(0.5 * 1000 + 0.3 * 100 + 0.2 * 200, StandingTiers.blend(100, 1000, 100, 200, true), EPSILON);
        assertEquals(0.25 * 1000 + 0.45 * 100 + 0.3 * 200, StandingTiers.blend(50, 1000, 100, 200, true), EPSILON);
        assertEquals(200, StandingTiers.blend(0, 1000, 100, 200, false), EPSILON);
        assertEquals(0.5 * 1000 + 0.5 * 200, StandingTiers.blend(100, 1000, 100, 200, false), EPSILON);
    }

    @Test
    void gainsAreMultipliedAndStopAtTheCeiling() {
        StandingRules.Row friendly = RULES.friendly();
        assertEquals(110, StandingTiers.change(300, 0, 100, friendly));
        int atCeiling = friendly.ceiling() - 300;
        assertEquals(atCeiling, StandingTiers.change(300, atCeiling, 500, friendly), "a gain at the ceiling stores nothing");
        assertEquals(atCeiling, StandingTiers.change(300, atCeiling - 10, 500, friendly), "a gain stops at the ceiling");
        assertEquals(0, StandingTiers.change(-2000, 0, 500, RULES.sealed()), "sealed factions take no gains");
    }

    @Test
    void lossesScaleWithTheLayersTierAndStopAtTheFloor() {
        StandingRules.Row own = RULES.own();
        assertEquals(-100, StandingTiers.change(500, 0, -100, own), "Friendly loses x1");
        assertEquals(700 - 150, StandingTiers.change(500, 700, -100, own), "Trusted loses x1.5");
        assertEquals(1500 - 200, StandingTiers.change(500, 1500, -100, own), "Sworn loses x2");
        int floor = StandingTier.MIN - 500;
        assertEquals(floor, StandingTiers.change(500, floor, -100, own), "a loss at -2500 stores nothing");
        assertEquals(floor, StandingTiers.change(500, floor + 20, -100, own), "a loss stops at -2500");
    }

    @Test
    void aCrimeRightAfterReachingTheCeilingShowsItsFullLoss() {
        StandingRules.Row friendly = RULES.friendly();
        int atCeiling = StandingTiers.change(300, 0, 10_000, friendly);
        int shownBefore = StandingTiers.shown(300, atCeiling, friendly);
        int afterCrime = StandingTiers.change(300, atCeiling, -200, friendly);
        assertEquals(StandingTier.TRUSTED, StandingTier.of(shownBefore));
        assertEquals(shownBefore - 300, StandingTiers.shown(300, afterCrime, friendly), "the whole loss, scaled x1.5 at Trusted, with nothing banked");
    }

    @Test
    void afterASwitchTheShownValueStopsInsideTheNewRowsCeiling() {
        int earnedAsMember = 1800;
        assertEquals(StandingTier.SWORN, StandingTier.of(StandingTiers.shown(500, earnedAsMember, RULES.own())));
        int asClosedEnemy = StandingTiers.shown(-1125, earnedAsMember, RULES.enemyClosed());
        assertEquals(-250, asClosedEnemy);
        assertEquals(StandingTier.WARY, StandingTier.of(asClosedEnemy));
        int asOpenEnemy = StandingTiers.shown(-1125, earnedAsMember, RULES.enemyOpen());
        assertEquals(StandingTier.FRIENDLY, StandingTier.of(asOpenEnemy));
        assertEquals(StandingTier.HATED, StandingTier.of(StandingTiers.shown(-2000, earnedAsMember, RULES.sealed())));
        assertEquals(asClosedEnemy - 100, StandingTiers.shown(-1125, StandingTiers.change(-1125, earnedAsMember, -100, RULES.enemyClosed()),
                RULES.enemyClosed()), "the next change works from the shown value");
    }

    @Test
    void thePriceFactorRunsFromWaryDearToSwornCheap() {
        assertEquals(1.10, StandingTiers.priceFactor(-2500), EPSILON);
        assertEquals(1.10, StandingTiers.priceFactor(-750), EPSILON);
        assertEquals(1.05, StandingTiers.priceFactor(-500), EPSILON);
        assertEquals(1.00, StandingTiers.priceFactor(-250), EPSILON);
        assertEquals(1.00, StandingTiers.priceFactor(0), EPSILON);
        assertEquals(1.00, StandingTiers.priceFactor(250), EPSILON);
        assertEquals(0.95, StandingTiers.priceFactor(875), EPSILON);
        assertEquals(0.90, StandingTiers.priceFactor(1500), EPSILON);
        assertEquals(0.90, StandingTiers.priceFactor(2500), EPSILON);
    }

    private static Relation freshRelation(StandingRules.Kind kind) {
        StandingRules.Row row = RULES.row(kind);
        int shown = StandingTiers.shown(row.start(), 0, row);
        Relation relation = Relation.of(StandingTier.of(StandingTiers.blend(0, shown, shown, shown, true)));
        for (double familiarity : FAMILIARITY) {
            for (boolean settlement : new boolean[]{true, false})
                assertEquals(relation, Relation.of(StandingTier.of(StandingTiers.blend(familiarity, shown, shown, shown, settlement))));
        }
        return relation;
    }

    private static void assertRow(StandingRules.Row row, int start, double gain, StandingTier highest) {
        assertEquals(start, row.start());
        assertEquals(gain, row.gain(), EPSILON);
        assertEquals(highest, row.highest());
    }
}

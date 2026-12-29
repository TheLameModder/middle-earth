package net.sevenstars.middleearth.features.wildlife.animals;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// A Stoutsnout's rider straddles a barrel that grows with the boar, and only ever dips below the seat.
class StoutsnoutRideTest {
    private static final float BODY_DIP = 0.5F / 16;

    @Test
    void legsSpreadToClearTheBarrel() {
        assertEquals(0.640, StoutsnoutRide.legRoll(1.0F), 0.005);
        assertEquals(0.903, StoutsnoutRide.legRoll(Stoutsnouts.GREAT_SCALE), 0.005);
    }

    @Test
    void theDipNeverRisesAboveTheSeat() {
        for (StoutsnoutRide.Gait gait : new StoutsnoutRide.Gait[]{StoutsnoutRide.WALK, StoutsnoutRide.RUN})
            for (float progress = 0; progress < 40; progress += 0.05F) {
                float drop = gait.drop(progress, 1.0F);
                assertTrue(drop >= 0 && drop <= BODY_DIP * 1.05F, "a dip of " + drop + " at " + progress);
            }
    }

    @Test
    void standingStillGivesNoDip() {
        assertEquals(0, StoutsnoutRide.WALK.drop(7.3F, 0.0F), 1e-6);
        assertEquals(0, StoutsnoutRide.RUN.lean(7.3F, 0.0F), 1e-6);
    }
}

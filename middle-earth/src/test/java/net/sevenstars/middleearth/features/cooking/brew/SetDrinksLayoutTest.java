package net.sevenstars.middleearth.features.cooking.brew;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Set-down vessels at full size: for many position hashes, every quarter vessel's handle points out of the block
 * (never across to a neighbour), and neighbouring 6 px bodies, turned as far as allowed, still don't touch.
 */
class SetDrinksLayoutTest {
    private static final double BODY = 6, PX = 16;
    private static final int SEEDS = 4096;

    @Test
    void handlesPointOutOfTheBlock() {
        for (long seed = -SEEDS; seed < SEEDS; seed++) {
            for (int slot = 0; slot < 4; slot++) {
                double yaw = Math.toRadians(SetDrinksLayout.quarterYaw(seed * 0x9E3779B97F4A7C15L, slot));
                // the handle's +z side, turned about y: x' = sin(yaw), z' = cos(yaw)
                double hx = Math.sin(yaw), hz = Math.cos(yaw);
                double toEdgeX = SetDrinksLayout.centreX(slot) < 0.5 ? -1 : 1, toEdgeZ = SetDrinksLayout.centreZ(slot) < 0.5 ? -1 : 1;
                boolean outward = hx * toEdgeX > 0.9 || hz * toEdgeZ > 0.9;
                assertTrue(outward, "slot " + slot + " seed " + seed + " handle points " + hx + ", " + hz);
            }
        }
    }

    @Test
    void neighbouringBodiesKeepApart() {
        double gap = (SetDrinksLayout.FAR - SetDrinksLayout.NEAR) * PX;
        // the widest a square body gets when turned up to 8.75 degrees off its edges
        double turn = Math.toRadians(8.75);
        double halfWidth = BODY / 2 * (Math.cos(turn) + Math.sin(turn));
        assertTrue(2 * halfWidth < gap, "bodies " + 2 * halfWidth + " px across, centres " + gap + " px apart");
    }
}

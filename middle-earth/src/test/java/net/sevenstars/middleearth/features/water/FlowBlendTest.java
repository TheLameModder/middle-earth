package net.sevenstars.middleearth.features.water;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The bilinear read between four cell vectors: exact at the corners, halfway at the middles, and a still cell beside a
 * moving one fades rather than steps.
 */
class FlowBlendTest {
    private static final float EPS = 1e-6f;

    @Test
    void cornersAreExact() {
        assertEquals(1, FlowBlend.bilinear(1, 2, 3, 4, 0, 0), EPS);
        assertEquals(2, FlowBlend.bilinear(1, 2, 3, 4, 1, 0), EPS);
        assertEquals(3, FlowBlend.bilinear(1, 2, 3, 4, 0, 1), EPS);
        assertEquals(4, FlowBlend.bilinear(1, 2, 3, 4, 1, 1), EPS);
    }

    @Test
    void middlesAreHalfway() {
        assertEquals(1.5f, FlowBlend.bilinear(1, 2, 3, 4, 0.5f, 0), EPS);
        assertEquals(2.5f, FlowBlend.bilinear(1, 2, 3, 4, 0.5f, 0.5f), EPS);
    }

    @Test
    void stillBesideMovingFadesInQuarters() {
        // the reads a 4-block cell gives: 0, 1/4, 1/2, 3/4 of the way across
        for (int i = 0; i < 4; i++) assertEquals(0.8f * i / 4f, FlowBlend.bilinear(0, 0.8f, 0, 0.8f, i / 4f, 0.3f), EPS);
    }
}

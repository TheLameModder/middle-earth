package net.sevenstars.middleearth.features.generation.gen.structure;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.sevenstars.middleearth.features.generation.noise.SimplexNoise;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The bank profile: the default gives exactly the bank structures had before banks could be set; a set bank meets the
 * floor at the wall, falls away steadily, is no steeper than its slope allows, reaches the natural ground by its
 * reach, and wanders no more than its jitter.
 */
class GroundBankTest {
    private static final GroundBank LONGBEARD = GroundBank.parse(json("{\"slope\": 3, \"max_run\": 24, \"jitter\": 4, \"jitter_scale\": 20, \"jitter_ramp\": 8}"));
    private static final float HEIGHT = 80f;

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    // the bank as MiddleEarthChunkGenerator worked it out before GroundBank
    private static float oldBank(float height, float diff, float distanceToEdge, int posX, int posZ) {
        float ragged = (float) (SimplexNoise.noise(posX / 5.0 + 311.0, posZ / 5.0 - 173.0) * 1.5f);
        float run = Math.abs(diff) * 2f < 3f ? 3f : Math.min(2f * Math.abs(diff), 10);
        float out = distanceToEdge > 0 ? Math.max(0f, distanceToEdge + ragged) : 0f;
        float t = Math.min(1f, out / run);
        float weight = 1f - t * t * (3f - 2f * t);
        return height - weight * diff;
    }

    @Test
    void defaultIsTheOldBankBitForBit() {
        assertEquals(11, GroundBank.DEFAULT.reach());
        for (int posX = -40; posX <= 40; posX += 3) {
            for (int posZ = -40; posZ <= 40; posZ += 7) {
                for (float diff = -16f; diff <= 16f; diff += 0.75f) {
                    for (float distance = 0f; distance <= 11f; distance += 0.37f) {
                        float expected = oldBank(HEIGHT, diff, distance, posX, posZ);
                        float actual = GroundBank.DEFAULT.banked(HEIGHT, diff, distance, GroundBank.DEFAULT.ragged(posX, posZ));
                        assertEquals(Float.floatToIntBits(expected), Float.floatToIntBits(actual), "diff " + diff + " distance " + distance);
                    }
                }
            }
        }
    }

    @Test
    void missingFieldsKeepTheDefault() {
        GroundBank bank = GroundBank.parse(json("{\"max_run\": 20}"));
        assertEquals(GroundBank.DEFAULT.slope(), bank.slope());
        assertEquals(GroundBank.DEFAULT.jitter(), bank.jitter());
        assertEquals(GroundBank.DEFAULT.jitterScale(), bank.jitterScale());
        assertEquals(GroundBank.DEFAULT.jitterRamp(), bank.jitterRamp());
        assertEquals(20f, bank.maxRun());
        assertEquals(23, bank.reach());
        assertEquals(29, LONGBEARD.reach());
    }

    @Test
    void badBanksAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> GroundBank.parse(json("{\"slope\": 0}")));
        assertThrows(IllegalArgumentException.class, () -> GroundBank.parse(json("{\"max_run\": 2}")));
        assertThrows(IllegalArgumentException.class, () -> GroundBank.parse(json("{\"jitter\": -1}")));
        assertThrows(IllegalArgumentException.class, () -> GroundBank.parse(json("{\"jitter_scale\": 0}")));
        assertThrows(IllegalArgumentException.class, () -> GroundBank.parse(json("{\"jitter_ramp\": -1}")));
    }

    @Test
    void meetsTheFloorAtTheWallAndFallsAwaySteadily() {
        for (float ragged = -LONGBEARD.jitter(); ragged <= LONGBEARD.jitter(); ragged += 0.5f) {
            for (float diff = -16f; diff < 0f; diff += 1f) {
                assertEquals(HEIGHT - diff, LONGBEARD.banked(HEIGHT, diff, 0f, ragged), 1e-4f);
                float previous = Float.POSITIVE_INFINITY;
                for (float distance = 0f; distance <= LONGBEARD.reach(); distance += 0.25f) {
                    float ground = LONGBEARD.banked(HEIGHT, diff, distance, ragged);
                    assertTrue(ground <= previous + 1e-4f, "rises at distance " + distance);
                    previous = ground;
                }
                assertEquals(HEIGHT, LONGBEARD.banked(HEIGHT, diff, LONGBEARD.reach(), ragged), 1e-4f);
            }
        }
    }

    // a smoothstep is at most 1.5 times its mean steepness, and the wander can stretch the distance by up to jitter / ramp
    @Test
    void noSteeperThanTheSlopeAllows() {
        float bound = 1.5f * (1f + LONGBEARD.jitter() / LONGBEARD.jitterRamp()) / LONGBEARD.slope();
        float step = 0.05f;
        for (float ragged = -LONGBEARD.jitter(); ragged <= LONGBEARD.jitter(); ragged += 0.5f) {
            // fills shallow enough that the run is slope blocks per block, not cut short by max_run
            for (float diff = -8f; diff < 0f; diff += 0.5f) {
                for (float distance = step; distance <= LONGBEARD.reach(); distance += step) {
                    float drop = LONGBEARD.banked(HEIGHT, diff, distance - step, ragged) - LONGBEARD.banked(HEIGHT, diff, distance, ragged);
                    assertTrue(drop / step <= bound + 1e-3f, "diff " + diff + " distance " + distance + " steepness " + drop / step);
                }
            }
        }
    }

    @Test
    void wandersNoMoreThanItsJitter() {
        for (int posX = -2000; posX <= 2000; posX += 13) {
            for (int posZ = -2000; posZ <= 2000; posZ += 17) {
                assertTrue(Math.abs(LONGBEARD.ragged(posX, posZ)) <= LONGBEARD.jitter() + 1e-4f);
            }
        }
    }
}

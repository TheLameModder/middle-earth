package net.sevenstars.middleearth.features.generation.gen.structure;

import com.google.gson.JsonObject;
import net.sevenstars.middleearth.features.generation.noise.SimplexNoise;

/**
 * The bank of ground between a structure piece's floor and the natural ground around it. Out from the piece the ground
 * eases back to its own height along a smoothstep, over slope blocks for each block of height to make up (at least
 * MIN_RUN, at most maxRun). Its outer edge wanders in and out by up to jitter blocks, in a pattern jitterScale blocks
 * across, and the wander grows from nothing at the piece's wall over the first jitterRamp blocks (0: the full wander
 * from the wall). reach is how far out from a piece the bank can change the ground.
 */
public record GroundBank(float slope, float maxRun, float jitter, double jitterScale, float jitterRamp, int reach) {
    public static final float MIN_RUN = 3f;

    /** the bank every structure had before banks could be set: reach stays at its old 11 so nothing it made changes */
    public static final GroundBank DEFAULT = new GroundBank(2f, 10f, 1.5f, 5.0, 0f, 11);

    /** a "middle-earth:bank" object; a missing field keeps DEFAULT's value */
    public static GroundBank parse(JsonObject json) {
        float slope = number(json, "slope", DEFAULT.slope);
        float maxRun = number(json, "max_run", DEFAULT.maxRun);
        float jitter = number(json, "jitter", DEFAULT.jitter);
        double scale = json.has("jitter_scale") ? json.get("jitter_scale").getAsDouble() : DEFAULT.jitterScale;
        float ramp = number(json, "jitter_ramp", DEFAULT.jitterRamp);
        if (slope <= 0 || maxRun < MIN_RUN || jitter < 0 || scale <= 0 || ramp < 0)
            throw new IllegalArgumentException("a bank needs slope > 0, max_run >= " + MIN_RUN + ", jitter >= 0, jitter_scale > 0 and jitter_ramp >= 0");
        return new GroundBank(slope, maxRun, jitter, scale, ramp, (int) Math.ceil(maxRun + jitter) + 1);
    }

    private static float number(JsonObject json, String key, float fallback) {
        return json.has(key) ? json.get(key).getAsFloat() : fallback;
    }

    /** the ground height distanceToEdge out from a piece whose floor lies diff below the natural height (diff < 0 fills) */
    public float banked(float height, float diff, float distanceToEdge, float ragged) {
        float run = Math.max(MIN_RUN, Math.min(maxRun, slope * Math.abs(diff)));
        float out = distanceToEdge > 0 ? Math.max(0f, distanceToEdge + ragged * ramp(distanceToEdge)) : 0f;
        float t = Math.min(1f, out / run);
        float weight = 1f - t * t * (3f - 2f * t);
        return height - weight * diff;
    }

    /** how far the bank's outer edge is pushed out (or pulled in) at this column */
    public float ragged(int posX, int posZ) {
        return (float) (SimplexNoise.noise(posX / jitterScale + 311.0, posZ / jitterScale - 173.0) * jitter);
    }

    private float ramp(float distanceToEdge) {
        return jitterRamp <= 0 ? 1f : Math.min(1f, distanceToEdge / jitterRamp);
    }
}

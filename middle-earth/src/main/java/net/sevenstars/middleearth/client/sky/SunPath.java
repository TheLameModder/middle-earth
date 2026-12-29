package net.sevenstars.middleearth.client.sky;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.math.MathHelper;

/**
 * Where the sun stands: vanilla's sky angle curve, the path the clouds, the sun shadows and the water light by. The sun
 * crosses the sky in the x-y plane, rising in the east (+x).
 */
@Environment(EnvType.CLIENT)
public final class SunPath {
    /** Below this sun height the moon takes over as the light. */
    public static final float NIGHT_BELOW = -0.05f;

    private SunPath() {
    }

    /** The sky angle, 0..1 over a day, 0 at noon. */
    public static float skyAngle(long timeOfDay, float tickProgress) {
        double d = MathHelper.fractionalPart((timeOfDay + tickProgress) / 24000.0 - 0.25);
        double e = 0.5 - Math.cos(d * Math.PI) / 2.0;
        return (float) (d * 2.0 + e) / 3.0f;
    }

    /** The sun's height: 1 at noon, -1 at midnight. */
    public static float sunY(long timeOfDay, float tickProgress) {
        return MathHelper.cos(skyAngle(timeOfDay, tickProgress) * MathHelper.TAU);
    }

    /** The sun's x: positive in the morning. */
    public static float sunX(long timeOfDay, float tickProgress) {
        return -MathHelper.sin(skyAngle(timeOfDay, tickProgress) * MathHelper.TAU);
    }
}

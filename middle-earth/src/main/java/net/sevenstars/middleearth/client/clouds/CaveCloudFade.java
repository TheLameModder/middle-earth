package net.sevenstars.middleearth.client.clouds;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ColorHelper;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.sevenstars.middleearth.common.weather.CanopyRoof;
import net.sevenstars.middleearth.features.generation.dimension.DimensionRegistryME;

/**
 * Fades vanilla's flat cloud plane out underground in Middle-earth, where it would otherwise draw through caves and
 * ravines that reach up past it in the tall mountains. Leaves overhead are not underground, so the canopy of a wood
 * never hides the sky. Middle-earth's own clouds need none of this: their march already stops at the rock.
 */
@Environment(EnvType.CLIENT)
public final class CaveCloudFade {
    // blocks below the column's top that count as underground; the way out is shorter so the clouds do not flicker
    // at a cave mouth
    static final double HIDE_BELOW = 4;
    static final double SHOW_ABOVE = 1;
    // change of the cloud opacity per tick
    private static final float FADE_SPEED = 0.04f;
    private static final float MAX_STEP_TICKS = 5;

    private static float visibility = 1;
    private static boolean hidden;
    private static double lastTime = Double.NaN;
    // render thread only
    private static final BlockPos.Mutable SCRATCH = new BlockPos.Mutable();

    private CaveCloudFade() {
    }

    /** The cloud colour with its opacity scaled by how far the fade has gone. */
    public static int fade(ClientWorld world, int color, Vec3d camera, long time, float tickProgress) {
        if (world == null || !DimensionRegistryME.isInMiddleEarth(world) || MeCloudRenderer.drawsIn(world)) {
            visibility = 1;
            hidden = false;
            lastTime = Double.NaN;
            return color;
        }
        int x = MathHelper.floor(camera.x), z = MathHelper.floor(camera.z);
        // the client holds only the motion-blocking height, which counts leaves and water: both are looked through
        double roof = CanopyRoof.roof(world, x, z, world.getTopY(Heightmap.Type.MOTION_BLOCKING, x, z), MathHelper.floor(camera.y), SCRATCH);
        hidden = underground(roof - camera.y, hidden);
        double now = time + tickProgress;
        float step = Double.isNaN(lastTime) ? 1 : (float) MathHelper.clamp(now - lastTime, 0, MAX_STEP_TICKS) * FADE_SPEED;
        lastTime = now;
        visibility = hidden ? Math.max(0, visibility - step) : Math.min(1, visibility + step);
        if (visibility >= 1) return color;
        return ColorHelper.withAlpha(Math.round(ColorHelper.getAlpha(color) * visibility), color);
    }

    /** True once the clouds have faded out entirely and need not be drawn. */
    public static boolean gone() {
        return hidden && visibility <= 0;
    }

    /** Whether the eye counts as underground, given how far the roof of its column is above it. */
    static boolean underground(double roofAbove, boolean wasHidden) {
        return wasHidden ? roofAbove > SHOW_ABOVE : roofAbove > HIDE_BELOW;
    }
}

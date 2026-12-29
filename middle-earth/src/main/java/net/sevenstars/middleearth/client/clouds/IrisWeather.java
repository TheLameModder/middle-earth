package net.sevenstars.middleearth.client.clouds;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.sevenstars.middleearth.client.settings.ShaderPacks;
import net.sevenstars.middleearth.common.weather.SkyFlashRule;

/**
 * Our weather under an Iris shader pack, which draws its own sky and reads only vanilla's values: what of ours has to
 * reach the pack through them. Without a pack none of this applies.
 */
@Environment(EnvType.CLIENT)
public final class IrisWeather {
    private static final long RECHECK_NS = 250_000_000L;

    private static boolean pack;
    private static boolean checked;
    private static long checkedNs;
    private static double lastCloudFlash = Double.NEGATIVE_INFINITY;

    private IrisWeather() {
    }

    /** Whether a shader pack draws the world; re-read a few times a second, since the lookup is reflective. */
    public static boolean pack() {
        long now = System.nanoTime();
        if (!checked || now - checkedNs > RECHECK_NS) {
            checked = true;
            pack = ShaderPacks.inUse();
            checkedNs = now;
        }
        return pack;
    }

    /** The sky flash for a flash just added, at this offset from the camera; returns the ticks to set, 0 for none. */
    public static int skyFlash(int kind, double dx, double dz, boolean hidden, boolean soft, double seconds) {
        boolean cloud = kind != SkyFlashRule.GROUND_KIND;
        int ticks = SkyFlashRule.ticks(kind, dx * dx + dz * dz, cloud && pack(), hidden, soft, seconds - lastCloudFlash);
        if (ticks > 0 && cloud) lastCloudFlash = seconds;
        return ticks;
    }

    /** Forgets the last flash, on leaving a world. */
    public static void clear() {
        lastCloudFlash = Double.NEGATIVE_INFINITY;
    }
}

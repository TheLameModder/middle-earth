package net.sevenstars.middleearth.common.weather;

/**
 * How much of vanilla's sky flash a flash of our lightning brings: a ground strike near by always, and under a shader
 * pack (which never sees our clouds light up) a flash in the cloud within reach as well, shorter from further off.
 * Never when flashes are hidden or lightning is soft, and in-cloud flashes no faster than a strobe gap. Pure, so it
 * holds on either side.
 */
public final class SkyFlashRule {
    /** a ground strike this near lights the whole sky, as it always has */
    public static final double GROUND_FLASH = 1500;
    /** under a pack, a flash in the cloud this near lights the sky too; further out it is only heard */
    public static final double CLOUD_FLASH = 3000;
    /** the fewest seconds between two of those, so a storm overhead doesn't strobe */
    public static final double CLOUD_FLASH_GAP = 0.4;
    public static final int GROUND_KIND = 1;

    private SkyFlashRule() {
    }

    /** Ticks of sky flash, 0 for none. */
    public static int ticks(int kind, double distSq, boolean pack, boolean hidden, boolean soft, double sinceCloudFlash) {
        if (hidden || soft) return 0;
        if (kind == GROUND_KIND) return distSq < GROUND_FLASH * GROUND_FLASH ? 2 : 0;
        if (!pack || distSq >= CLOUD_FLASH * CLOUD_FLASH || sinceCloudFlash < CLOUD_FLASH_GAP) return 0;
        return distSq < GROUND_FLASH * GROUND_FLASH ? 2 : 1;
    }
}

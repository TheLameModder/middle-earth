package net.sevenstars.middleearth.client.appearance;

import java.util.Locale;

/** Heights for the customisation screen, in blocks: a body at scale 1 stands 1.8 blocks, the size it really has in game. */
public final class HeightUnits {
    public static final float BLOCKS_AT_SCALE_ONE = 1.8F;

    private HeightUnits() {
    }

    public static String blocks(float scale) {
        return String.format(Locale.ROOT, "%.2f", scale * BLOCKS_AT_SCALE_ONE);
    }
}

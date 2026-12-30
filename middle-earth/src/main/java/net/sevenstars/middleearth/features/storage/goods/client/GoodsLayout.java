package net.sevenstars.middleearth.features.storage.goods.client;

import net.sevenstars.middleearth.features.storage.goods.GoodsBoxBlock;

import java.util.Random;

/**
 * Where a goods box draws its goods, in model pixels: the opening, the bed's height at each fill step, the items lying
 * on the bed before the box is near full, then the pile of 4, 3 and 1 items that rises above the rim. Built once per
 * kind; the arrays hold x, z and a quarter turn per item.
 */
final class GoodsLayout {
    // the pile's centre and the half spacing of its 2 x 2, as in a campfire's items
    private static final float CENTRE = 8F, QUARTER = 2.9F;
    private static final float[] PILE_FOUR = {
        CENTRE - QUARTER, CENTRE - QUARTER, 0, CENTRE + QUARTER, CENTRE - QUARTER, 1,
        CENTRE - QUARTER, CENTRE + QUARTER, 3, CENTRE + QUARTER, CENTRE + QUARTER, 2};
    private static final float[] PILE_THREE = {
        CENTRE, CENTRE - QUARTER * 0.75F, 1, CENTRE - QUARTER * 0.75F, CENTRE + QUARTER * 0.55F, 0,
        CENTRE + QUARTER * 0.75F, CENTRE + QUARTER * 0.55F, 2};
    private static final float[] PILE_ONE = {CENTRE, CENTRE, 3};
    // the crate's lying items keep to the far half, which a standing eye sees over the near wall
    private static final float[] CRATE_LYING = {5.5F, 5F, 0, 9F, 4.5F, 1, 4.5F, 8.5F, 2, 8.5F, 8F, 3};
    private static final int BED_SEED = 7;

    static final GoodsLayout CRATE = new GoodsLayout(1, 14, 6, 8, CRATE_LYING, 4F, 3F, 13F, 0.58F, 0.86F);
    static final GoodsLayout BASKET = new GoodsLayout(3, 10, 3, 5, scaled(CRATE_LYING, 1, 14, 3, 10), 5F, 5F, 11F, 0.70F, 0.30F);

    final float opening, width;
    final int firstPileStep, lastStep;
    final float[] lying, bed;
    /** The bed's icons and its base, as fractions of the item's own colour. */
    final float bedShade, baseShade;

    private GoodsLayout(float opening, float width, int firstPileStep, int lastStep, float[] lying,
                        float bedPitch, float bedMin, float bedMax, float bedShade, float baseShade) {
        this.opening = opening;
        this.width = width;
        this.firstPileStep = firstPileStep;
        this.lastStep = lastStep;
        this.lying = lying;
        this.bed = bed(opening, width, bedPitch, bedMin, bedMax);
        this.bedShade = bedShade;
        this.baseShade = baseShade * bedShade;
    }

    static GoodsLayout of(GoodsBoxBlock.Kind kind) {
        return kind == GoodsBoxBlock.Kind.BASKET ? BASKET : CRATE;
    }

    /** The bed's height for a fill step. */
    float level(int step) {
        if (this == BASKET) return 10.02F;
        // steps 1 to 5 rise from 6 to 12 px, inside the 14 px wall; from step 6 the bed is level with the rim
        return step < firstPileStep ? 6F + (step - 1) * 1.5F : 13.98F;
    }

    float[] pileLayer(int layer) {
        return layer == 0 ? PILE_FOUR : layer == 1 ? PILE_THREE : PILE_ONE;
    }

    // icons on a staggered grid with a little jitter, kept inside the box so none hangs over its sides
    private static float[] bed(float opening, float width, float pitch, float min, float max) {
        Random random = new Random(BED_SEED);
        float[] spots = new float[3 * 64];
        int n = 0, row = 0;
        for (float z = opening + pitch / 2; z <= opening + width - pitch / 2 + 0.01F; z += pitch, row++) {
            for (float x = opening + pitch / 2 + (row % 2) * pitch / 2; x <= opening + width; x += pitch) {
                spots[n++] = clamp(x + random.nextFloat() - 0.5F, min, max);
                spots[n++] = clamp(z + random.nextFloat() - 0.5F, min, max);
                spots[n++] = random.nextInt(4);
            }
        }
        float[] out = new float[n];
        System.arraycopy(spots, 0, out, 0, n);
        return out;
    }

    private static float[] scaled(float[] spots, float fromOpening, float fromWidth, float toOpening, float toWidth) {
        float[] out = spots.clone();
        for (int i = 0; i < out.length; i += 3) {
            out[i] = toOpening + (spots[i] - fromOpening) * toWidth / fromWidth;
            out[i + 1] = toOpening + (spots[i + 1] - fromOpening) * toWidth / fromWidth;
        }
        return out;
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }
}

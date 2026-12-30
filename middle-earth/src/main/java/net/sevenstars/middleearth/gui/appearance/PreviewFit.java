package net.sevenstars.middleearth.gui.appearance;

/**
 * Sizes the appearance preview. Every body is drawn to one scale, set so the tallest player height fills the room
 * given, and all stand on the same line, so the result never depends on the size the player is now.
 */
public final class PreviewFit {
    // Guards against a body with no height before its dimensions are known
    private static final float MIN_BLOCKS = 0.1F;

    private PreviewFit() {
    }

    /**
     * Pixels per block for a body of the shown height, rendered at the given height in blocks: the tallest fills the
     * room, everyone else in proportion, and nothing past the room. With no tallest known, the shown body fills it.
     */
    public static float pixelsPerBlock(float shown, float tallest, float renderedBlocks, int room) {
        float fill = tallest > 0 ? Math.min(1F, shown / tallest) : 1F;
        return room * fill / Math.max(renderedBlocks, MIN_BLOCKS);
    }

    /** How far above the feet, in blocks, the window's middle falls, so the feet rest the gap above its bottom. */
    public static float lift(float pixelsPerBlock, int window, int footGap) {
        return (window / 2F - footGap) / pixelsPerBlock;
    }
}

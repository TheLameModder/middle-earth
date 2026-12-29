package net.sevenstars.middleearth.client.lod;

/**
 * Whether the far view still draws after the opaque terrain. It falls back to drawing first, for the rest of the
 * session, only after several frames in a row whose draw after the terrain never ran (a renderer that replaces the
 * world's passes). A single missed frame, as a second world render or a resize can cause, changes nothing. Pure
 * state, no game classes, so it can be checked on its own.
 */
public final class LateDraw {
    /** Missed frames in a row that make the far view draw first from then on. */
    public static final int MISSES_BEFORE_FALLBACK = 3;

    private int misses;
    private boolean late = true;

    /** At the start of each frame: whether last frame's draw was still waiting. True while the draw stays late. */
    public boolean frameStart(boolean lastStillPending) {
        if (late && lastStillPending && ++misses >= MISSES_BEFORE_FALLBACK) late = false;
        return late;
    }

    /** The late draw ran: the run of misses starts again. */
    public void drawn() {
        misses = 0;
    }

    public boolean late() {
        return late;
    }
}

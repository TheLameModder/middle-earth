package net.sevenstars.middleearth.perf.memory;

/**
 * Who counts as playing, for the memory governor. Pure rules over plain readings, so both sides can be checked
 * without a game.
 * <p>
 * A client is idle only when nobody can see a pause: out of a world, paused, the window unfocused for half a minute,
 * or a screen other than chat held open. Standing still in the world is play, however long it lasts. While other
 * players are connected to this game's own server (LAN), it is always play. A dedicated server is idle only with
 * nobody online; an integrated server follows its client.
 * <p>
 * Any non-chat screen counts as idle, so an inventory or crafting screen held open on a remote server is idle too.
 * That is harmless: calm needs ten quiet seconds first, and closing the screen ends it on that frame.
 */
public final class PlayIdle {
    /** How long the window must stay unfocused before it counts as idle. */
    public static final long UNFOCUSED_IDLE_NS = 30_000_000_000L;

    /** The screen in front of the world. */
    public enum Screen { NONE, CHAT, OTHER }

    private PlayIdle() {
    }

    /**
     * Whether someone is playing on this client.
     *
     * @param inWorld         a world is loaded
     * @param paused          the game is paused (singleplayer, not open to LAN)
     * @param screen          the screen in front of the world
     * @param focused         the window has focus
     * @param unfocusedForNs  how long the window has been without focus; ignored while focused
     * @param playersOnServer players on this game's own server, 0 when playing on a remote one
     */
    public static boolean clientPlaying(boolean inWorld, boolean paused, Screen screen, boolean focused,
                                        long unfocusedForNs, int playersOnServer) {
        if (!inWorld) return false;
        if (playersOnServer > 1) return true;
        if (paused) return false;
        if (!focused) return unfocusedForNs < UNFOCUSED_IDLE_NS;
        return screen != Screen.OTHER;
    }

    /** Whether a dedicated server has anyone playing. */
    public static boolean dedicatedPlaying(int playersOnline) {
        return playersOnline > 0;
    }
}

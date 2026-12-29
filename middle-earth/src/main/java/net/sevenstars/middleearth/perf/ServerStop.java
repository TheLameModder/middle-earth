package net.sevenstars.middleearth.perf;

import net.minecraft.server.MinecraftServer;

/**
 * Whether the server is stopping. Once it is, our pacing stands back and the stop runs as vanilla's would: no
 * generation lookahead or extra tickets, no paced or held unloads, no save-lane holds. A gametest can force it for
 * one synchronous check.
 */
public final class ServerStop {
    private static volatile boolean forced;

    private ServerStop() {
    }

    public static boolean stopping(MinecraftServer server) {
        return forced || !server.isRunning();
    }

    /** Forced on for a test, in strict runs only; the test turns it off again before it returns. */
    public static void forceForTests(boolean on) {
        if (on && !ServerThreadCheck.ON) throw new IllegalStateException("the server stop is forced only in strict test runs");
        forced = on;
    }

    public static boolean forced() {
        return forced;
    }
}

package net.sevenstars.middleearth.perf;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

/**
 * In gametests and bench runs (strictChecks, on with lightShardsStrict), throws when a player is added to, moved in
 * or removed from a world's player-distance tracking off the server thread. Those trackers aren't thread-safe, and a
 * write from another thread can leave one that never settles. Off in release: its mixin isn't applied.
 */
public final class ServerThreadCheck {
    public static final boolean ON = PerfSettings.flag("strictChecks", PerfSettings.flag("lightShardsStrict", false));
    private static volatile Thread serverThread;

    private ServerThreadCheck() {
    }

    public static void register() {
        if (!ON) return;
        ServerLifecycleEvents.SERVER_STARTING.register(server -> serverThread = server.getThread());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> serverThread = null);
    }

    public static void check(String what) {
        Thread owner = serverThread;
        if (owner != null && Thread.currentThread() != owner)
            throw new IllegalStateException(what + " ran on " + Thread.currentThread().getName() + ", not the server thread");
    }
}

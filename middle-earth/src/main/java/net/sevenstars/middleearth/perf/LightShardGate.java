package net.sevenstars.middleearth.perf;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Whether light maps are sharded (see ShardedNibbleMap): not with a mod that replaces the light engine or the chunk
 * system around it, nor with lightShards=false. A pure decision, so the mixin plugin can use it before any game class
 * loads and tests can cover every case.
 */
public final class LightShardGate {
    private static final Logger LOGGER = LoggerFactory.getLogger("middle-earth/perf");

    private LightShardGate() {
    }

    public static boolean on(boolean lightModPresent, boolean chunkSystemReplaced, boolean shardsFlag) {
        return shardsFlag && !lightModPresent && !chunkSystemReplaced;
    }

    /** The decision, logged once with its inputs; from the mixin plugin. */
    public static boolean decideAndLog(boolean lightModPresent, boolean chunkSystemReplaced, boolean shardsFlag) {
        boolean on = on(lightModPresent, chunkSystemReplaced, shardsFlag);
        LOGGER.info("Light map shards {} (light engine mod {}, chunk system replaced {}, lightShards {})",
                on ? "on" : "off", lightModPresent, chunkSystemReplaced, shardsFlag);
        return on;
    }
}

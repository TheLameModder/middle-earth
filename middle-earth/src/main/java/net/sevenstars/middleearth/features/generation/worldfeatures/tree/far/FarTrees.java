package net.sevenstars.middleearth.features.generation.worldfeatures.tree.far;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.server.world.ServerWorld;
import net.sevenstars.middleearth.features.generation.dimension.DimensionRegistryME;

/**
 * Far trees from generated chunks: worldgen records a summary of every tree it places (FarTreeRecorder) into a table
 * kept beside the world (FarTreeTable), and the server sends players the summaries of chunks beyond their view
 * (FarTreePush), for far views to draw. Off unless the server is started with -Dmiddleearth.farTrees=true while its
 * cost is being measured.
 */
public final class FarTrees {
    public static final boolean ENABLED = Boolean.getBoolean("middleearth.farTrees");
    private static final int SAVE_TICKS = 600;

    private FarTrees() {
    }

    public static void register() {
        // the payload type is known on both sides even while off, so a client can register for it
        PayloadTypeRegistry.playS2C().register(FarTreePush.Payload.ID, FarTreePush.Payload.CODEC);
        if (!ENABLED) return;
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            ServerWorld world = server.getWorld(DimensionRegistryME.ME_WORLD_KEY);
            if (world == null) return;
            FarTreePush.tick(server, world);
            FarTreeTable table = FarTreeTable.currentOrNull();
            if (table != null && server.getTicks() % SAVE_TICKS == 0) table.tick(System.currentTimeMillis());
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            FarTreePush.clear();
            FarTreeTable.close();
        });
    }
}

package net.sevenstars.middleearth.features.world.standing.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.features.world.standing.StandingSyncPayload;
import net.sevenstars.middleearth.features.world.standing.StandingTier;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/** Holds your own faction tiers from the server, for the reputation screen. Cleared when you leave a world. */
@Environment(EnvType.CLIENT)
public final class StandingClient {
    private static final Map<Identifier, StandingTier> TIERS = new HashMap<>();

    private StandingClient() {}

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(StandingSyncPayload.ID, (payload, context) -> {
            TIERS.clear();
            for (StandingSyncPayload.Entry entry : payload.factions())
                TIERS.put(entry.faction(), entry.tier());
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> TIERS.clear());
    }

    public static @Nullable StandingTier tier(Identifier faction) {
        return TIERS.get(faction);
    }
}

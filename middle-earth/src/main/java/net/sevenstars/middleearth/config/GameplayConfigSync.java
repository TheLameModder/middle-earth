package net.sevenstars.middleearth.config;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;

import java.util.HashMap;
import java.util.Map;

/**
 * Sends the server's gameplay config to each player on join and to everyone after a reload or reset. Values travel
 * by their config key (see {@link SyncedInts}), so a client on a slightly different version keeps the values it shares
 * with the server in step. A client too old to know this payload is simply not sent it and uses its own file.
 */
public final class GameplayConfigSync {
    // longest key and most keys a payload may carry
    private static final int MAX_KEY_LENGTH = 64, MAX_VALUES = 256;
    private static MinecraftServer server;

    private GameplayConfigSync() {
    }

    public static void register() {
        PayloadTypeRegistry.playS2C().register(Payload.ID, Payload.CODEC);
        ServerLifecycleEvents.SERVER_STARTED.register(s -> server = s);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> server = null);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, s) -> send(handler.player));
    }

    public static void send(ServerPlayerEntity player) {
        if (ServerPlayNetworking.canSend(player, Payload.ID)) ServerPlayNetworking.send(player, new Payload(GameplayConfigME.SYNCED.snapshot()));
    }

    public static void syncAll() {
        MinecraftServer s = server;
        if (s == null) return;
        s.execute(() -> s.getPlayerManager().getPlayerList().forEach(GameplayConfigSync::send));
    }

    public record Payload(Map<String, Integer> values) implements CustomPayload {
        public static final Id<Payload> ID = new Id<>(Identifier.of(MiddleEarth.MOD_ID, "gameplay_values"));
        public static final PacketCodec<RegistryByteBuf, Payload> CODEC = PacketCodecs.<RegistryByteBuf, String, Integer, Map<String, Integer>>map(
                HashMap::new, PacketCodecs.string(MAX_KEY_LENGTH), PacketCodecs.VAR_INT, MAX_VALUES).xmap(Payload::new, Payload::values);

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }
}

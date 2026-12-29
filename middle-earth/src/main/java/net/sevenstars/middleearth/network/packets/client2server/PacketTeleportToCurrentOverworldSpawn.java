package net.sevenstars.middleearth.network.packets.client2server;

import net.minecraft.server.network.ServerPlayerEntity;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.config.ServerConfigME;
import net.sevenstars.api.network.contexts.ServerPacketContext;
import net.sevenstars.api.network.packets.ClientToServerPacket;
import net.sevenstars.middleearth.features.onboarding.OnboardingGate;
import net.sevenstars.middleearth.resources.datas.races.RaceUtil;
import net.sevenstars.middleearth.features.generation.dimension.DimensionRegistryME;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.util.Identifier;

/**
 * The return from Middle-earth to the overworld. Refused unless the server allows it, the player is in Middle-earth
 * and holds a Starlight Phial (creative players excepted); the phial is used up.
 */
public class PacketTeleportToCurrentOverworldSpawn extends ClientToServerPacket<PacketTeleportToCurrentOverworldSpawn> {
    public static final Id<PacketTeleportToCurrentOverworldSpawn> ID = new Id<>(Identifier.of(MiddleEarth.MOD_ID, "packet_teleport_to_current_overworld_spawn"));
    public static final PacketTeleportToCurrentOverworldSpawn INSTANCE = new PacketTeleportToCurrentOverworldSpawn();
    public static final PacketCodec<RegistryByteBuf, PacketTeleportToCurrentOverworldSpawn> CODEC = PacketCodec.unit(INSTANCE);

    @Override
    public Id<PacketTeleportToCurrentOverworldSpawn> getId() {
        return ID;
    }

    @Override
    public PacketCodec<RegistryByteBuf, PacketTeleportToCurrentOverworldSpawn> streamCodec() {
        return CODEC;
    }

    @Override
    public void process(ServerPacketContext context) {
        handle(context.player(), this);
    }

    /** Whether the player was sent back to the overworld. */
    public static boolean handle(ServerPlayerEntity player, PacketTeleportToCurrentOverworldSpawn packet) {
        if (!ServerConfigME.ENABLE_RETURN_TO_OVERWORLD) return false;
        if (!DimensionRegistryME.isInMiddleEarth(player.getEntityWorld())) return false;
        if (!player.isCreative() && !OnboardingGate.holdsPhial(player)) return false;

        DimensionRegistryME.teleportPlayerToOverworld(player);
        RaceUtil.reset(player);
        if (ServerConfigME.ENABLE_KEEP_RACE_ON_DIMENSION_SWAP) {
            RaceUtil.initializeRace(player);
        } else {
            RaceUtil.reset(player);
        }
        OnboardingGate.usePhial(player);
        return true;
    }
}

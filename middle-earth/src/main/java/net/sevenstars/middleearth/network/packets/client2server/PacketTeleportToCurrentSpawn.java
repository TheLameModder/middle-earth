package net.sevenstars.middleearth.network.packets.client2server;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.api.network.contexts.ServerPacketContext;
import net.sevenstars.api.network.packets.ClientToServerPacket;
import net.sevenstars.middleearth.features.onboarding.OnboardingGate;
import net.sevenstars.middleearth.resources.datas.factions.data.SpawnData;
import net.sevenstars.middleearth.resources.persistent_datas.PlayerDataService;
import net.sevenstars.middleearth.features.generation.dimension.DimensionRegistryME;

/**
 * "Continue as your character": back to an onboarded player's own Middle-earth spawn. Taken only from a player the
 * server offered onboarding to (the offer is used up) or who holds a Starlight Phial.
 */
public class PacketTeleportToCurrentSpawn extends ClientToServerPacket<PacketTeleportToCurrentSpawn> {
    public static final Id<PacketTeleportToCurrentSpawn> ID = new Id<>(Identifier.of(MiddleEarth.MOD_ID, "packet_teleport_current_spawn"));
    public static final PacketCodec<RegistryByteBuf, PacketTeleportToCurrentSpawn> CODEC = PacketCodec.tuple(
            PacketCodecs.BOOLEAN, p -> p.welcomeNeeded,
            PacketTeleportToCurrentSpawn::new
    );
    private final boolean welcomeNeeded;

    public PacketTeleportToCurrentSpawn(boolean welcomeNeeded){
        this.welcomeNeeded = welcomeNeeded;
    }
    @Override
    public Id<PacketTeleportToCurrentSpawn> getId() {
        return ID;
    }

    @Override
    public PacketCodec<RegistryByteBuf, PacketTeleportToCurrentSpawn> streamCodec() {
        return CODEC;
    }

    @Override
    public void process(ServerPacketContext context) {
        handle(context.player(), this);
    }

    /** Whether the player was sent to their spawn. */
    public static boolean handle(ServerPlayerEntity player, PacketTeleportToCurrentSpawn packet) {
        if (!PlayerDataService.playerPassedOnboarding(player)) return false;
        boolean offered = OnboardingGate.take(player) != null;
        if (!offered && !OnboardingGate.holdsPhial(player)) return false;

        SpawnData spawnData = PlayerDataService.getPlayerSpawnData(player, player.getEntityWorld());
        if (spawnData == null) return false;
        BlockPos spawnCoordinates = spawnData.getBlockPos();
        if (spawnCoordinates == null) return false;
        DimensionRegistryME.teleportPlayerToMe(player, spawnCoordinates.toCenterPos(), true, packet.welcomeNeeded);
        return true;
    }
}

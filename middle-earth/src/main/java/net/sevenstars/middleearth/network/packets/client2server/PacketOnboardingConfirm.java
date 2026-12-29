package net.sevenstars.middleearth.network.packets.client2server;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.server.network.ServerPlayerEntity;
import net.sevenstars.api.network.contexts.ServerPacketContext;
import net.sevenstars.api.network.packets.ClientToServerPacket;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.generation.dimension.DimensionRegistryME;
import net.sevenstars.middleearth.features.onboarding.OnboardingGate;

/**
 * The end of onboarding: the chosen race, disposition, faction and spawn, as ids only. The server takes it only from a
 * player it offered onboarding to, checks the choice against the faction, and works out the destination itself
 * (see {@link OnboardingGate#confirm}).
 */
public class PacketOnboardingConfirm extends ClientToServerPacket<PacketOnboardingConfirm> {
    public static final Id<PacketOnboardingConfirm> ID = new Id<>(MiddleEarth.id("packet_onboarding_confirm"));
    /** Longer than any race, faction or spawn id; anything longer is refused while decoding. */
    public static final int MAX_TEXT_LENGTH = 128;
    public static final PacketCodec<RegistryByteBuf, PacketOnboardingConfirm> CODEC = PacketCodec.tuple(
            PacketCodecs.string(MAX_TEXT_LENGTH), p -> p.raceId,
            PacketCodecs.string(MAX_TEXT_LENGTH), p -> p.disposition,
            PacketCodecs.string(MAX_TEXT_LENGTH), p -> p.factionId,
            PacketCodecs.string(MAX_TEXT_LENGTH), p -> p.spawnId,
            PacketOnboardingConfirm::new
    );

    private final String raceId;
    private final String disposition;
    private final String factionId;
    private final String spawnId;

    public PacketOnboardingConfirm(String raceId, String disposition, String factionId, String spawnId) {
        this.raceId = raceId;
        this.disposition = disposition;
        this.factionId = factionId;
        this.spawnId = spawnId;
    }

    @Override
    public Id<PacketOnboardingConfirm> getId() {
        return ID;
    }

    @Override
    public PacketCodec<RegistryByteBuf, PacketOnboardingConfirm> streamCodec() {
        return CODEC;
    }

    @Override
    public void process(ServerPacketContext context) {
        handle(context.player(), this);
    }

    /** Applies the choice and, when it is accepted, sends the player to their spawn. */
    public static OnboardingGate.Result handle(ServerPlayerEntity player, PacketOnboardingConfirm packet) {
        OnboardingGate.Result result = OnboardingGate.confirm(player, packet.raceId, packet.disposition, packet.factionId, packet.spawnId);
        if (result.accepted() && result.destination() != null) {
            DimensionRegistryME.teleportPlayerToMe(player, result.destination(), true, true);
        }
        return result;
    }
}

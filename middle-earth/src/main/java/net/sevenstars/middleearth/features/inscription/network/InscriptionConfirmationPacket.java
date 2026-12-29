package net.sevenstars.middleearth.features.inscription.network;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.server.network.ServerPlayerEntity;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.inscription.gui.InscriptionTableScreenHandler;
import net.sevenstars.api.network.contexts.ServerPacketContext;
import net.sevenstars.api.network.packets.ClientToServerPacket;

/**
 * The inscribe button. The server acts only on the player's open inscription screen with this sync id, and works the
 * recipe and cost out again itself (see {@link InscriptionTableScreenHandler#enchantItem}).
 */
public class InscriptionConfirmationPacket extends ClientToServerPacket<InscriptionConfirmationPacket> {
    public static final Id<InscriptionConfirmationPacket> ID = new Id<>(MiddleEarth.id("inscription_confirmation_packet"));
    public static final PacketCodec<RegistryByteBuf, InscriptionConfirmationPacket> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, p -> p.syncId,
            InscriptionConfirmationPacket::new
    );

    private final int syncId;

    public InscriptionConfirmationPacket(int syncId) {
        this.syncId = syncId;
    }

    @Override
    public Id<InscriptionConfirmationPacket> getId() {
        return ID;
    }

    @Override
    public PacketCodec<RegistryByteBuf, InscriptionConfirmationPacket> streamCodec() {
        return CODEC;
    }

    @Override
    public void process(ServerPacketContext context) {
        handle(context.player(), this);
    }

    public static void handle(ServerPlayerEntity player, InscriptionConfirmationPacket packet) {
        InscriptionTableScreenHandler table = InscriptionTableScreenHandler.openFor(player, packet.syncId);
        if (table != null) {
            table.enchantItem();
        }
    }
}

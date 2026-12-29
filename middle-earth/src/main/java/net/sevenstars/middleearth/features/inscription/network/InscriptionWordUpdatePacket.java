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
 * A word chosen or taken back on the inscription screen. The server acts only on the player's open inscription screen
 * with this sync id, while they can use it, and adds only a word that table offers (see
 * {@link InscriptionTableScreenHandler#selectWord}).
 */
public class InscriptionWordUpdatePacket extends ClientToServerPacket<InscriptionWordUpdatePacket> {
    public static final Id<InscriptionWordUpdatePacket> ID = new Id<>(MiddleEarth.id("inscription_word_update_packet"));
    /** Longer than any inscription word; anything longer is refused while decoding. */
    public static final int MAX_WORD_LENGTH = 32;
    public static final PacketCodec<RegistryByteBuf, InscriptionWordUpdatePacket> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, p -> p.syncId,
            PacketCodecs.BOOLEAN, p -> p.add,
            PacketCodecs.string(MAX_WORD_LENGTH), p -> p.word,
            InscriptionWordUpdatePacket::new
    );

    private final int syncId;
    private final boolean add;
    private final String word;

    public InscriptionWordUpdatePacket(int syncId, boolean add, String word) {
        this.syncId = syncId;
        this.add = add;
        this.word = word;
    }

    @Override
    public Id<InscriptionWordUpdatePacket> getId() {
        return ID;
    }

    @Override
    public PacketCodec<RegistryByteBuf, InscriptionWordUpdatePacket> streamCodec() {
        return CODEC;
    }

    @Override
    public void process(ServerPacketContext context) {
        handle(context.player(), this);
    }

    public static void handle(ServerPlayerEntity player, InscriptionWordUpdatePacket packet) {
        InscriptionTableScreenHandler table = InscriptionTableScreenHandler.openFor(player, packet.syncId);
        if (table == null) return;
        if (packet.add) {
            table.selectWord(packet.word);
        } else {
            table.deselectWord(packet.word);
        }
    }
}

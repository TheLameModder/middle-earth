package net.sevenstars.middleearth.features.smithing.network;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.sevenstars.api.network.contexts.ServerPacketContext;
import net.sevenstars.api.network.packets.ClientToServerPacket;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.smithing.block.shapingAnvil.ShapingAnvilBlockEntity;
import net.sevenstars.middleearth.features.smithing.gui.shapinganvil.ShapingAnvilScreenHandler;

/**
 * The shape picked on the shaping-anvil screen, as its place in the anvil's shape list, or {@link #REFRESH_REQUEST}
 * when the screen opens and wants the list sent. The server acts only on the anvil of the player's own open anvil
 * screen, while they can still use it, and only on an index that names one of its shapes.
 */
public class AnvilIndexPacket extends ClientToServerPacket<AnvilIndexPacket> {
    public static final Id<AnvilIndexPacket> ID = new Id<>(MiddleEarth.id("anvil_index_packet"));
    public static final PacketCodec<RegistryByteBuf, AnvilIndexPacket> CODEC = PacketCodec.tuple(
            PacketCodecs.INTEGER, p -> p.index,
            AnvilIndexPacket::new
    );

    /** Asks for the anvil's shapes to be sent to the screen instead of picking one. */
    public static final int REFRESH_REQUEST = -1;

    private final int index;

    public AnvilIndexPacket(int index) {
        this.index = index;
    }

    public int getIndex() {
        return index;
    }

    @Override
    public Id<AnvilIndexPacket> getId() {
        return ID;
    }

    @Override
    public PacketCodec<RegistryByteBuf, AnvilIndexPacket> streamCodec() {
        return CODEC;
    }

    @Override
    public void process(ServerPacketContext context) {
        handle(context.player(), this);
    }

    public static void handle(ServerPlayerEntity player, AnvilIndexPacket packet) {
        if (!(player.currentScreenHandler instanceof ShapingAnvilScreenHandler screen) || !screen.canUse(player)) return;
        if (packet.index == REFRESH_REQUEST) {
            screen.updateScreen();
            return;
        }
        ShapingAnvilBlockEntity anvil = screen.anvil();
        if (anvil != null) {
            anvil.chooseShape((ServerWorld) player.getEntityWorld(), packet.index);
        }
    }
}

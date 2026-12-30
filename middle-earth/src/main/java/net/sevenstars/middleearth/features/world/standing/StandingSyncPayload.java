package net.sevenstars.middleearth.features.world.standing;

import io.netty.handler.codec.DecoderException;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;

import java.util.ArrayList;
import java.util.List;

/** Your own standing tier with each faction, as names for your client; never numbers, and never anyone else's. */
public record StandingSyncPayload(List<Entry> factions) implements CustomPayload {
    public static final Id<StandingSyncPayload> ID = new Id<>(MiddleEarth.id("standing_sync"));
    public static final PacketCodec<PacketByteBuf, StandingSyncPayload> CODEC = PacketCodec.of(StandingSyncPayload::write, StandingSyncPayload::read);
    static final int MAX_FACTIONS = 256;

    public record Entry(Identifier faction, StandingTier tier) {}

    private void write(PacketByteBuf buf) {
        buf.writeVarInt(factions.size());
        for (Entry entry : factions) {
            buf.writeIdentifier(entry.faction);
            buf.writeVarInt(entry.tier.ordinal());
        }
    }

    private static StandingSyncPayload read(PacketByteBuf buf) {
        int count = buf.readVarInt();
        if (count < 0 || count > MAX_FACTIONS)
            throw new DecoderException("Standing for " + count + " factions");
        List<Entry> factions = new ArrayList<>(count);
        for (int i = 0; i < count; i++)
            factions.add(new Entry(buf.readIdentifier(), StandingTier.byIndex(buf.readVarInt())));
        return new StandingSyncPayload(factions);
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}

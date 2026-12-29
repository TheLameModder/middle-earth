package net.sevenstars.middleearth.features.generation.worldfeatures.tree.far;

import io.netty.buffer.ByteBuf;

/**
 * One generated tree as far views draw it, in about 9 bytes: where its trunk stands in its chunk, its base and height,
 * where its crown starts, how wide the crown is and which way it leans, and the block of its trunk (by raw registry id,
 * which the server and client share). Plain data, so it can be packed and tested without a game.
 */
public record FarTreeSummary(int localX, int localZ, int baseY, int height, int crownBottom, int crownRadius, int leanX, int leanZ, int species) {
    public static final int MAX_LEAN = 7;
    private static final int BYTE = 0xFF;

    /** the same values clamped to what the packed form holds */
    public static FarTreeSummary of(int localX, int localZ, int baseY, int height, int crownBottom, int crownRadius, int leanX, int leanZ, int species) {
        return new FarTreeSummary(localX & 15, localZ & 15, clamp(baseY, Short.MIN_VALUE, Short.MAX_VALUE), clamp(height, 0, BYTE),
                clamp(crownBottom, 0, BYTE), clamp(crownRadius, 0, BYTE), clamp(leanX, -MAX_LEAN, MAX_LEAN), clamp(leanZ, -MAX_LEAN, MAX_LEAN), Math.max(0, species));
    }

    public void write(ByteBuf buf) {
        buf.writeByte(localX << 4 | localZ);
        buf.writeShort(baseY);
        buf.writeByte(height);
        buf.writeByte(crownBottom);
        buf.writeByte(crownRadius);
        buf.writeByte((leanX + MAX_LEAN + 1) << 4 | (leanZ + MAX_LEAN + 1));
        writeVarInt(buf, species);
    }

    public static FarTreeSummary read(ByteBuf buf) {
        int local = buf.readUnsignedByte();
        int baseY = buf.readShort();
        int height = buf.readUnsignedByte(), bottom = buf.readUnsignedByte(), radius = buf.readUnsignedByte();
        int lean = buf.readUnsignedByte();
        return new FarTreeSummary(local >> 4, local & 15, baseY, height, bottom, radius, (lean >> 4) - MAX_LEAN - 1, (lean & 15) - MAX_LEAN - 1, readVarInt(buf));
    }

    static void writeVarInt(ByteBuf buf, int value) {
        while ((value & ~0x7F) != 0) {
            buf.writeByte(value & 0x7F | 0x80);
            value >>>= 7;
        }
        buf.writeByte(value);
    }

    static int readVarInt(ByteBuf buf) {
        int value = 0, shift = 0, b;
        do {
            b = buf.readUnsignedByte();
            value |= (b & 0x7F) << shift;
            shift += 7;
        } while ((b & 0x80) != 0 && shift < 35);
        return value;
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}

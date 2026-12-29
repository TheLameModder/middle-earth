package net.sevenstars.middleearth.perf.net;

import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.util.AttributeKey;
import jdk.jfr.FlightRecorder;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.common.CustomPayloadS2CPacket;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.mixin.perf.ClientConnectionAccessor;
import net.sevenstars.middleearth.mixin.perf.ServerCommonNetworkHandlerAccessor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Function;

/**
 * A packet meter for the server's outgoing traffic, for measuring network changes before and after.
 * <p>
 * It counts every server-to-client packet as it is encoded: per packet type, per custom payload, per block-entity
 * update type and per player connection. It also counts the bytes that reach the socket (after compression and the
 * length prefix) and the flushes. It runs only with -Dmiddleearth.netStats=true; without it the encoder hook is never
 * applied and nothing here loads. Singleplayer's own connection skips encoding altogether, so it measures dedicated
 * servers and LAN guests.
 * <p>
 * Reports go to "/middle_earth perf net", to a JFR event once a second, and to netstats.csv in the game folder when the
 * server stops. Counters are LongAdders written on the Netty threads and read from the server thread.
 */
public final class NetStats {
    public static final boolean ENABLED = Boolean.getBoolean("middleearth.netStats");
    private static final int TOP_TYPES = 15;
    private static final double KB = 1024.0;
    private static final AttributeKey<Link> LINK = AttributeKey.valueOf("middleearth_netstats");
    private static final Function<Identifier, Stat> NEW_STAT = id -> new Stat();

    private static final Map<Identifier, Stat> PACKETS = new ConcurrentHashMap<>();
    private static final Map<Identifier, Stat> PAYLOADS = new ConcurrentHashMap<>();
    private static final Map<Identifier, Stat> BLOCK_ENTITIES = new ConcurrentHashMap<>();
    private static final Map<Channel, Link> LINKS = new ConcurrentHashMap<>();
    // connections that have closed since the last reset, so their traffic still counts in the totals
    private static final Link DEPARTED = new Link();
    private static volatile long since = System.nanoTime();
    private static long lastWire, lastRaw, lastPackets, lastFlushes;

    private NetStats() {
    }

    /** One kind of packet: how many were sent and their encoded size. */
    private static final class Stat {
        final LongAdder count = new LongAdder();
        final LongAdder bytes = new LongAdder();
    }

    /** One player connection's traffic. */
    private static final class Link {
        volatile String player = "joining";
        final LongAdder raw = new LongAdder();
        final LongAdder wire = new LongAdder();
        final LongAdder packets = new LongAdder();
        final LongAdder flushes = new LongAdder();

        void addTo(Link total) {
            total.raw.add(raw.sum());
            total.wire.add(wire.sum());
            total.packets.add(packets.sum());
            total.flushes.add(flushes.sum());
        }

        void reset() {
            raw.reset();
            wire.reset();
            packets.reset();
            flushes.reset();
        }
    }

    /** Sits at the head of a connection's pipeline and sees the bytes as they go to the socket. */
    private static final class WireCounter extends ChannelOutboundHandlerAdapter {
        private final Link link;

        WireCounter(Link link) {
            this.link = link;
        }

        @Override
        public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
            if (msg instanceof ByteBuf buf) link.wire.add(buf.readableBytes());
            super.write(ctx, msg, promise);
        }

        @Override
        public void flush(ChannelHandlerContext ctx) throws Exception {
            link.flushes.increment();
            super.flush(ctx);
        }
    }

    /** From onInitialize: names connections after their players, and sets up the JFR event and the dump on stop. */
    public static void register() {
        if (!ENABLED) return;
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            Channel channel = ((ClientConnectionAccessor) ((ServerCommonNetworkHandlerAccessor) handler).middleearth$connection()).middleearth$channel();
            if (channel != null) link(channel).player = handler.player.getNameForScoreboard();
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> writeCsv(FabricLoader.getInstance().getGameDir().resolve("netstats.csv")));
        FlightRecorder.addPeriodicEvent(NetStatsEvent.class, NetStats::emitEvent);
        MiddleEarth.LOGGER.logInfoMsg("Packet meter on: /middle_earth perf net");
    }

    /** From the encoder, on a Netty thread: one server-to-client packet, encoded to this many bytes. */
    public static void encoded(Channel channel, Packet<?> packet, int bytes) {
        Link link = link(channel);
        link.raw.add(bytes);
        link.packets.increment();
        record(PACKETS, packet.getPacketType().id(), bytes);
        if (packet instanceof CustomPayloadS2CPacket custom) {
            record(PAYLOADS, custom.payload().getId().id(), bytes);
        } else if (packet instanceof BlockEntityUpdateS2CPacket update) {
            record(BLOCK_ENTITIES, Registries.BLOCK_ENTITY_TYPE.getId(update.getBlockEntityType()), bytes);
        }
    }

    private static void record(Map<Identifier, Stat> table, Identifier id, int bytes) {
        if (id == null) return;
        Stat stat = table.get(id);
        if (stat == null) stat = table.computeIfAbsent(id, NEW_STAT);
        stat.count.increment();
        stat.bytes.add(bytes);
    }

    // the first packet on a connection sets up its counters and puts the wire counter at the head of its pipeline
    private static Link link(Channel channel) {
        Link link = channel.attr(LINK).get();
        if (link != null) return link;
        Link fresh = new Link();
        link = channel.attr(LINK).setIfAbsent(fresh);
        if (link != null) return link;
        LINKS.put(channel, fresh);
        channel.pipeline().addFirst("middleearth_netstats", new WireCounter(fresh));
        channel.closeFuture().addListener(future -> {
            Link gone = LINKS.remove(channel);
            if (gone != null) gone.addTo(DEPARTED);
        });
        return fresh;
    }

    /** Starts a fresh measuring window. */
    public static void reset() {
        for (Map<Identifier, Stat> table : List.of(PACKETS, PAYLOADS, BLOCK_ENTITIES)) table.clear();
        for (Link link : LINKS.values()) link.reset();
        DEPARTED.reset();
        since = System.nanoTime();
    }

    /** For the command: totals and rates since the last reset, each player's traffic, and the heaviest packet kinds. */
    public static List<String> describe() {
        List<String> out = new ArrayList<>();
        if (!ENABLED) {
            out.add("Packet meter off: start the server with -Dmiddleearth.netStats=true");
            return out;
        }
        double seconds = Math.max(1e-3, (System.nanoTime() - since) / 1e9);
        Link total = total();
        out.add(String.format(Locale.ROOT, "Out over %.0f s: %.1f KB/s on the wire (%.1f KB/s before compression), %.0f packets/s, %.0f flushes/s",
                seconds, total.wire.sum() / KB / seconds, total.raw.sum() / KB / seconds, total.packets.sum() / seconds, total.flushes.sum() / seconds));
        for (Link link : LINKS.values()) {
            out.add(String.format(Locale.ROOT, "  %s: %.1f KB/s, %.0f packets/s, %.0f flushes/s", link.player,
                    link.wire.sum() / KB / seconds, link.packets.sum() / seconds, link.flushes.sum() / seconds));
        }
        for (Row row : heaviest()) {
            out.add(String.format(Locale.ROOT, "  %s %s: %.1f KB/s, %.1f/s", row.kind, row.id,
                    row.stat.bytes.sum() / KB / seconds, row.stat.count.sum() / seconds));
        }
        return out;
    }

    private record Row(String kind, Identifier id, Stat stat) {
    }

    private static List<Row> rows() {
        List<Row> rows = new ArrayList<>();
        PACKETS.forEach((id, stat) -> rows.add(new Row("packet", id, stat)));
        PAYLOADS.forEach((id, stat) -> rows.add(new Row("payload", id, stat)));
        BLOCK_ENTITIES.forEach((id, stat) -> rows.add(new Row("block entity", id, stat)));
        return rows;
    }

    private static List<Row> heaviest() {
        List<Row> rows = rows();
        rows.sort(Comparator.comparingLong((Row r) -> r.stat.bytes.sum()).reversed());
        return rows.subList(0, Math.min(TOP_TYPES, rows.size()));
    }

    private static Link total() {
        Link total = new Link();
        DEPARTED.addTo(total);
        for (Link link : LINKS.values()) link.addTo(total);
        return total;
    }

    // one JFR record a second with that second's traffic
    private static synchronized void emitEvent() {
        Link total = total();
        long wire = total.wire.sum(), raw = total.raw.sum(), packets = total.packets.sum(), flushes = total.flushes.sum();
        NetStatsEvent e = new NetStatsEvent();
        // a reset in between makes the totals drop: that second starts from zero
        e.wireBytes = Math.max(0, wire - lastWire);
        e.rawBytes = Math.max(0, raw - lastRaw);
        e.packets = Math.max(0, packets - lastPackets);
        e.flushes = Math.max(0, flushes - lastFlushes);
        e.players = LINKS.size();
        e.commit();
        lastWire = wire;
        lastRaw = raw;
        lastPackets = packets;
        lastFlushes = flushes;
    }

    private static void writeCsv(Path file) {
        double seconds = Math.max(1e-3, (System.nanoTime() - since) / 1e9);
        StringBuilder csv = new StringBuilder("kind,id,count,bytes,bytesPerSecond\n");
        for (Row row : rows()) {
            csv.append(row.kind).append(',').append(row.id).append(',').append(row.stat.count.sum()).append(',')
                    .append(row.stat.bytes.sum()).append(',').append(String.format(Locale.ROOT, "%.1f", row.stat.bytes.sum() / seconds)).append('\n');
        }
        Link total = total();
        csv.append("total,wire,").append(total.packets.sum()).append(',').append(total.wire.sum()).append(',')
                .append(String.format(Locale.ROOT, "%.1f", total.wire.sum() / seconds)).append('\n');
        try {
            Files.writeString(file, csv, StandardCharsets.UTF_8);
        } catch (IOException e) {
            MiddleEarth.LOGGER.logError("Could not write the packet meter's " + file + ": " + e);
        }
    }
}

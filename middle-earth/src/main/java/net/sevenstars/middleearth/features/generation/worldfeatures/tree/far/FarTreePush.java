package net.sevenstars.middleearth.features.generation.worldfeatures.tree.far;

import io.netty.buffer.ByteBuf;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.LongAdder;

/**
 * Sends each player the tree summaries of the chunks in a ring beyond their view distance, nearest first. The server
 * alone picks the ring, from where it knows the player is; nothing about far trees ever comes from the client. The
 * main thread only snapshots players and sends what is ready; a worker builds the batches, each player capped per
 * second, and a chunk is sent again when worldgen records trees in it.
 */
public final class FarTreePush {
    private static final Logger LOG = LoggerFactory.getLogger("FarTreePush");
    static final int FAR_CHUNKS = Integer.getInteger("middleearth.farTreeChunks", 48);
    private static final int PERIOD_TICKS = 10;
    private static final int CHUNKS_PER_SECOND = Integer.getInteger("middleearth.farTreeChunksPerSecond", 64);
    private static final int CHUNKS_PER_BATCH = Math.max(1, CHUNKS_PER_SECOND * PERIOD_TICKS / 20);
    private static final int SENDS_PER_TICK = 64;
    // sent chunks this far past the ring are forgotten, so coming back sends them again
    private static final int FORGET_MARGIN = 4;
    // every chunk offset within the far distance, nearest first
    private static final int[][] RING = ring(FAR_CHUNKS);

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ME far tree push");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.setUncaughtExceptionHandler((th, e) -> LOG.error("Far tree push thread failed", e));
        return t;
    });
    private static final AtomicBoolean BUSY = new AtomicBoolean();
    private static final ConcurrentLinkedQueue<Long> FRESH = new ConcurrentLinkedQueue<>();
    private static final ConcurrentLinkedQueue<Ready> READY = new ConcurrentLinkedQueue<>();
    // touched only on the worker
    private static final Map<UUID, Seen> SEEN = new HashMap<>();

    static final LongAdder BYTES = new LongAdder(), CHUNKS = new LongAdder(), PAYLOADS = new LongAdder(), BATCH_NANOS = new LongAdder();
    // main-thread time taking the players' snapshot, and how many snapshots were taken
    static final LongAdder SNAPSHOT_NANOS = new LongAdder(), SNAPSHOTS = new LongAdder();

    private FarTreePush() {
    }

    /** a chunk has (new) trees on record: anyone it was sent to gets it again */
    static void fresh(int chunkX, int chunkZ) {
        FRESH.add(FarTreeTable.chunkKey(chunkX, chunkZ)); // drained by the worker every batch, players or not
    }

    static void tick(MinecraftServer server, ServerWorld world) {
        for (int i = 0; i < SENDS_PER_TICK; i++) {
            Ready r = READY.poll();
            if (r == null) break;
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(r.player);
            if (player != null && player.getEntityWorld() == world) ServerPlayNetworking.send(player, r.payload);
        }
        if (server.getTicks() % PERIOD_TICKS != 0 || !BUSY.compareAndSet(false, true)) return;
        long start = System.nanoTime();
        List<At> players = new ArrayList<>();
        for (ServerPlayerEntity p : world.getPlayers())
            if (ServerPlayNetworking.canSend(p, Payload.ID)) players.add(new At(p.getUuid(), p.getChunkPos().x, p.getChunkPos().z));
        FarTreeTable table = FarTreeTable.of(world);
        int view = server.getPlayerManager().getViewDistance();
        SNAPSHOT_NANOS.add(System.nanoTime() - start);
        SNAPSHOTS.increment();
        WORKER.execute(() -> {
            try {
                build(table, players, view);
            } finally {
                BUSY.set(false);
            }
        });
    }

    static void clear() {
        WORKER.execute(SEEN::clear);
        READY.clear();
        FRESH.clear();
    }

    private static void build(FarTreeTable table, List<At> players, int view) {
        long start = System.nanoTime();
        for (Long key; (key = FRESH.poll()) != null; ) for (Seen s : SEEN.values()) s.sent.remove(key.longValue());
        SEEN.keySet().retainAll(players.stream().map(At::player).toList());
        for (At at : players) {
            Payload p = batch(table, SEEN.computeIfAbsent(at.player, u -> new Seen()), at.chunkX, at.chunkZ, view);
            if (p != null) READY.add(new Ready(at.player, p));
        }
        BATCH_NANOS.add(System.nanoTime() - start);
    }

    /** the next chunks one player should be sent, nearest first, up to the cap; null when there are none */
    static Payload batch(FarTreeTable table, Seen seen, int chunkX, int chunkZ, int view) {
        if (seen.chunkX != chunkX || seen.chunkZ != chunkZ) {
            seen.chunkX = chunkX;
            seen.chunkZ = chunkZ;
            seen.cursor = 0;
            int forget = FAR_CHUNKS + FORGET_MARGIN;
            seen.sent.removeIf(k -> Math.abs((int) (k >> 32) - chunkX) > forget || Math.abs((int) k - chunkZ) > forget);
        }
        List<Entry> entries = new ArrayList<>();
        int skipped = -1;
        for (; seen.cursor < RING.length && entries.size() < CHUNKS_PER_BATCH; seen.cursor++) {
            int[] o = RING[seen.cursor];
            if (Math.max(Math.abs(o[0]), Math.abs(o[1])) <= view) continue;
            int cx = chunkX + o[0], cz = chunkZ + o[1];
            long key = FarTreeTable.chunkKey(cx, cz);
            if (seen.sent.contains(key)) continue;
            FarTreeSummary[] trees = table.chunk(cx, cz);
            if (trees == null) {
                // its region is still being read: come back to it next time
                if (skipped < 0) skipped = seen.cursor;
                continue;
            }
            seen.sent.add(key);
            if (trees.length > 0) entries.add(new Entry(cx, cz, trees));
        }
        if (skipped >= 0) seen.cursor = Math.min(seen.cursor, skipped);
        if (seen.cursor >= RING.length) seen.cursor = 0;
        if (entries.isEmpty()) return null;
        Payload p = new Payload(entries);
        CHUNKS.add(entries.size());
        PAYLOADS.increment();
        BYTES.add(p.size());
        return p;
    }

    private static int[][] ring(int far) {
        List<int[]> out = new ArrayList<>();
        for (int dx = -far; dx <= far; dx++)
            for (int dz = -far; dz <= far; dz++)
                if (dx * dx + dz * dz <= far * far) out.add(new int[]{dx, dz});
        out.sort(Comparator.comparingInt(o -> o[0] * o[0] + o[1] * o[1]));
        return out.toArray(new int[0][]);
    }

    /** how many chunks the ring holds outside a view distance */
    static int ringChunks(int view) {
        return (int) Arrays.stream(RING).filter(o -> Math.max(Math.abs(o[0]), Math.abs(o[1])) > view).count();
    }

    static final class Seen {
        final LongOpenHashSet sent = new LongOpenHashSet();
        int chunkX = Integer.MIN_VALUE, chunkZ = Integer.MIN_VALUE, cursor;
    }

    private record At(UUID player, int chunkX, int chunkZ) {
    }

    private record Ready(UUID player, Payload payload) {
    }

    public record Entry(int chunkX, int chunkZ, FarTreeSummary[] trees) {
    }

    /** a batch of chunks' far tree summaries, server to client only */
    public record Payload(List<Entry> entries) implements CustomPayload {
        public static final Id<Payload> ID = new Id<>(Identifier.of(MiddleEarth.MOD_ID, "far_trees"));
        public static final PacketCodec<RegistryByteBuf, Payload> CODEC = PacketCodec.of(Payload::write, Payload::read);

        private void write(ByteBuf buf) {
            FarTreeSummary.writeVarInt(buf, entries.size());
            for (Entry e : entries) {
                buf.writeInt(e.chunkX);
                buf.writeInt(e.chunkZ);
                FarTreeSummary.writeVarInt(buf, e.trees.length);
                for (FarTreeSummary t : e.trees) t.write(buf);
            }
        }

        private static Payload read(ByteBuf buf) {
            int n = FarTreeSummary.readVarInt(buf);
            List<Entry> entries = new ArrayList<>(Math.min(n, CHUNKS_PER_BATCH * 4));
            for (int i = 0; i < n; i++) {
                int cx = buf.readInt(), cz = buf.readInt(), count = FarTreeSummary.readVarInt(buf);
                FarTreeSummary[] trees = new FarTreeSummary[count];
                for (int j = 0; j < count; j++) trees[j] = FarTreeSummary.read(buf);
                entries.add(new Entry(cx, cz, trees));
            }
            return new Payload(entries);
        }

        int size() {
            ByteBuf buf = io.netty.buffer.Unpooled.buffer();
            write(buf);
            return buf.readableBytes();
        }

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }
}

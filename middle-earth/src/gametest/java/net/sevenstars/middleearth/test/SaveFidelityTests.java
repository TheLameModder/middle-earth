package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.SerializedChunk;
import net.minecraft.world.storage.StorageIoWorker;
import net.sevenstars.middleearth.config.WeatherConfigME;
import net.sevenstars.middleearth.perf.coldsave.ColdCompactor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * A saved chunk reloads exactly as it was saved, through the normal save path, a cold pack and an expanded pack:
 *  - finished chunks: blocks, block entities, heightmaps, biomes and ticks come back identical (light and the two
 *    clocks a reload moves on are left out);
 *  - chunks stopped part way (after features, after biomes) come back at the same status with identical contents, and
 *    then finish without error;
 *  - an entity comes back with the same id, position and data.
 * The round trip runs twice in one session, in two regions, to catch caches keyed by object identity. River ice
 * catch-up is off while it runs, so only saving is measured.
 */
public class SaveFidelityTests {
    private static final int RZ = -181;

    @GameTest(maxTicks = 12000)
    public void savedChunksReloadExactly(TestContext context) {
        roundTrip(context, 231);
    }

    @GameTest(maxTicks = 12000)
    public void savedChunksReloadExactlyAgain(TestContext context) {
        roundTrip(context, 232);
    }

    @GameTest(maxTicks = 4000)
    public void entitiesReloadExactly(TestContext context) {
        ServerWorld world = context.getWorld();
        TestRegions.clear(context, world, 233, RZ);
        ChunkPos pos = new ChunkPos(233 * 32 + 16, RZ * 32 + 16);
        world.getChunk(pos.x, pos.z);
        ArmorStandEntity stand = new ArmorStandEntity(world, pos.getStartX() + 8.5, 300, pos.getStartZ() + 8.5);
        stand.setNoGravity(true);
        stand.setCustomName(Text.literal("fidelity"));
        world.spawnEntity(stand);
        UUID id = stand.getUuid();
        double x = stand.getX(), y = stand.getY(), z = stand.getZ();
        context.waitAndRun(40, () -> waitUntilGone(context, world, id, 0, () -> {
            world.setChunkForced(pos.x, pos.z, true);
            waitUntilBack(context, world, id, 0, back -> {
                world.setChunkForced(pos.x, pos.z, false);
                context.assertEquals(x, back.getX(), "x after reloading");
                context.assertEquals(y, back.getY(), "y after reloading");
                context.assertEquals(z, back.getZ(), "z after reloading");
                context.assertTrue(back instanceof ArmorStandEntity, "still an armour stand");
                context.assertTrue(back.hasNoGravity(), "keeps its saved flags");
                context.assertEquals("fidelity", back.getCustomName() == null ? null : back.getCustomName().getString(), "keeps its name");
                context.complete();
            });
        }));
    }

    private static void roundTrip(TestContext context, int rx) {
        int savedBudget = WeatherConfigME.ICE_CATCH_UP_BUDGET;
        WeatherConfigME.ICE_CATCH_UP_BUDGET = 0;
        Area a = new Area(context, rx);
        int x0 = rx * 32 + 6, z0 = RZ * 32 + 6;
        // finished chunks, and two stopped part way well clear of them (and of the region's edges)
        List<ChunkPos> chunks = new ArrayList<>();
        for (int dz = 0; dz < 5; dz++) {
            for (int dx = 0; dx < 5; dx++) chunks.add(a.generate(new ChunkPos(x0 + dx, z0 + dz), ChunkStatus.FULL));
        }
        ChunkPos features = a.generate(new ChunkPos(rx * 32 + 22, RZ * 32 + 8), ChunkStatus.FEATURES);
        ChunkPos biomes = a.generate(new ChunkPos(rx * 32 + 22, RZ * 32 + 22), ChunkStatus.BIOMES);
        chunks.add(features);
        chunks.add(biomes);

        a.afterUnload(() -> {
            Map<ChunkPos, NbtCompound> saved = new HashMap<>();
            for (ChunkPos pos : chunks) {
                NbtCompound nbt = a.read(pos);
                context.assertTrue(nbt != null, "chunk " + pos + " was saved");
                saved.put(pos, nbt);
            }
            // 1. the normal save path
            a.compareReloaded(saved, "after saving");
            a.afterUnload(() -> {
                // 2. packed
                a.pack(result -> {
                    context.assertTrue(result.contains("packed"), "region packed: " + result);
                    for (ChunkPos pos : chunks) context.assertTrue(a.read(pos) != null, "chunk " + pos + " is still saved after packing");
                    a.compareReloaded(saved, "after packing");
                    a.afterUnload(() -> {
                        // 3. expanded back into a region file
                        ColdCompactor.expandRegion(a.world, a.rx, RZ).join();
                        a.worker.completeAll(true).join();
                        a.compareReloaded(saved, "after expanding");
                        // the part-way chunks still finish
                        for (ChunkPos pos : List.of(features, biomes)) {
                            Chunk done = a.world.getChunk(pos.x, pos.z, ChunkStatus.FULL, true);
                            context.assertTrue(done != null && done.getStatus() == ChunkStatus.FULL, "chunk " + pos + " finishes after reloading");
                        }
                        WeatherConfigME.ICE_CATCH_UP_BUDGET = savedBudget;
                        context.complete();
                    });
                });
            });
        });
    }

    private static void waitUntilGone(TestContext context, ServerWorld world, UUID id, int waited, Runnable next) {
        if (world.getEntityAnyDimension(id) == null) next.run();
        else if (waited > 2400) context.assertTrue(false, "entity never unloaded");
        else context.waitAndRun(20, () -> waitUntilGone(context, world, id, waited + 20, next));
    }

    private static void waitUntilBack(TestContext context, ServerWorld world, UUID id, int waited, java.util.function.Consumer<Entity> next) {
        Entity back = world.getEntityAnyDimension(id);
        if (back != null) next.accept(back);
        else if (waited > 1200) context.assertTrue(false, "entity never came back");
        else context.waitAndRun(20, () -> waitUntilBack(context, world, id, waited + 20, next));
    }

    /** One test's chunks, the status each was generated to, and the storage behind them. */
    private static final class Area {
        final TestContext context;
        final ServerWorld world;
        final int rx;
        final StorageIoWorker worker;
        final Map<ChunkPos, ChunkStatus> status = new HashMap<>();

        Area(TestContext context, int rx) {
            this.context = context;
            this.world = context.getWorld();
            this.rx = rx;
            this.worker = (StorageIoWorker) world.getChunkManager().chunkLoadingManager.getWorker();
            TestRegions.clear(context, world, rx, RZ);
        }

        ChunkPos generate(ChunkPos pos, ChunkStatus to) {
            world.getChunk(pos.x, pos.z, to, true);
            status.put(pos, to);
            return pos;
        }

        NbtCompound read(ChunkPos pos) {
            Optional<NbtCompound> nbt = worker.readChunkData(pos).join();
            return nbt.orElse(null);
        }

        // loads each chunk at the status it was saved at (which never advances a saved chunk) and serialises it again
        void compareReloaded(Map<ChunkPos, NbtCompound> saved, String when) {
            for (Map.Entry<ChunkPos, NbtCompound> e : saved.entrySet()) {
                ChunkPos pos = e.getKey();
                ChunkStatus to = status.get(pos);
                Chunk chunk = world.getChunk(pos.x, pos.z, to, true);
                context.assertTrue(chunk != null, "chunk " + pos + " loads " + when);
                context.assertEquals(to, chunk.getStatus(), "chunk " + pos + " status " + when);
                NbtCompound again = SerializedChunk.fromChunk(world, chunk).serialize();
                // vanilla's convert() fills a status's missing worldgen heightmaps on load; that's allowed only
                // before noise, since every chunk from noise on saves its heightmaps
                NbtCompound savedMaps = e.getValue().getCompoundOrEmpty("Heightmaps");
                NbtCompound againMaps = again.getCompoundOrEmpty("Heightmaps");
                for (String key : List.copyOf(againMaps.getKeys())) {
                    if (savedMaps.contains(key)) continue;
                    context.assertTrue(to.isEarlierThan(ChunkStatus.NOISE), "chunk " + pos + " (" + to + ") was saved without its " + key + " heightmap");
                    againMaps.remove(key);
                }
                String diff = firstDifference("", comparable(e.getValue()), comparable(again));
                context.assertTrue(diff == null, "chunk " + pos + " (" + to + ") reloads as saved " + when + ": " + diff);
            }
        }

        void pack(java.util.function.Consumer<String> next) {
            String result = ColdCompactor.pack(world, rx, RZ).join();
            if (result.startsWith("another region")) context.waitAndRun(10, () -> pack(next));
            else next.accept(result);
        }

        void afterUnload(Runnable next) {
            afterUnload(0, next);
        }

        private void afterUnload(int waited, Runnable next) {
            context.waitAndRun(20, () -> {
                boolean loaded = false;
                for (ChunkPos pos : status.keySet()) {
                    // part-way chunks never count as loaded, so their holder is checked too
                    loaded = world.getChunkManager().chunkLoadingManager.getCurrentChunkHolder(pos.toLong()) != null || read(pos) == null;
                    if (loaded) break;
                }
                if (!loaded) next.run();
                else if (waited > 2400) context.assertTrue(false, "test chunks never unloaded");
                else afterUnload(waited + 20, next);
            });
        }
    }

    // the chunk without light and the clocks a reload moves on; heightmaps stay, since they feed later generation
    private static NbtCompound comparable(NbtCompound chunk) {
        NbtCompound out = chunk.copy();
        out.remove("LastUpdate");
        out.remove("InhabitedTime");
        out.remove("isLightOn");
        NbtList sections = out.getListOrEmpty("sections");
        for (int i = 0; i < sections.size(); i++) {
            if (sections.get(i) instanceof NbtCompound section) {
                section.remove("BlockLight");
                section.remove("SkyLight");
            }
        }
        return out;
    }

    // the path to the first value that differs, or null if the two are equal
    private static String firstDifference(String path, NbtElement a, NbtElement b) {
        if (a == null || b == null) return a == b ? null : path + ": " + (a == null ? "missing in the saved copy" : "missing after reloading");
        if (a instanceof NbtCompound ca && b instanceof NbtCompound cb) {
            for (String key : ca.getKeys()) {
                String d = firstDifference(path + "/" + key, ca.get(key), cb.get(key));
                if (d != null) return d;
            }
            for (String key : cb.getKeys()) {
                if (!ca.contains(key)) return path + "/" + key + ": only after reloading";
            }
            return null;
        }
        if (a instanceof NbtList la && b instanceof NbtList lb) {
            if (la.size() != lb.size()) return path + ": " + la.size() + " entries saved, " + lb.size() + " after reloading";
            for (int i = 0; i < la.size(); i++) {
                String d = firstDifference(path + "[" + i + "]", la.get(i), lb.get(i));
                if (d != null) return d;
            }
            return null;
        }
        return a.equals(b) ? null : path + ": " + clip(a) + " saved, " + clip(b) + " after reloading";
    }

    private static String clip(NbtElement e) {
        String s = e.toString();
        return s.length() > 80 ? s.substring(0, 77) + "..." : s;
    }
}

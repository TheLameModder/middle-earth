package net.sevenstars.middleearth.test;

import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.storage.RegionFile;
import net.minecraft.world.storage.StorageIoWorker;
import net.sevenstars.middleearth.mixin.coldsave.RegionBasedStorageAccessor;
import net.sevenstars.middleearth.mixin.coldsave.StorageIoWorkerAccessor;
import net.sevenstars.middleearth.perf.coldsave.ColdSaves;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The test world is kept between runs, so a test working in a fixed region first removes what an earlier run left
 * there: the region file, its pack and any half-written pack, and the region's entity and POI files.
 */
final class TestRegions {
    private TestRegions() {
    }

    static void clear(TestContext context, ServerWorld world, int rx, int rz) {
        StorageIoWorkerAccessor io = (StorageIoWorkerAccessor) (StorageIoWorker) world.getChunkManager().chunkLoadingManager.getWorker();
        RegionBasedStorageAccessor storage = (RegionBasedStorageAccessor) (Object) io.middleearth$coldStorage();
        Path dir = storage.middleearth$coldDirectory();
        String name = "r." + rx + "." + rz;
        // a chunk of the region still in memory could be saved back over the cleared files later
        for (int z = 0; z < 32; z++) {
            for (int x = 0; x < 32; x++) {
                context.assertFalse(world.getChunkManager().isChunkLoaded(rx * 32 + x, rz * 32 + z),
                        "region " + rx + ", " + rz + " has chunk " + new ChunkPos(rx * 32 + x, rz * 32 + z) + " loaded before the test; can't clear it");
            }
        }
        String failed = io.<String>middleearth$coldRun(() -> {
            for (ChunkPos pending : io.middleearth$coldPending().keySet()) {
                if (pending.getRegionX() == rx && pending.getRegionZ() == rz) return "chunk " + pending + " is still waiting to be saved";
            }
            try {
                RegionFile open = storage.middleearth$coldOpenFiles().remove(ChunkPos.toLong(rx, rz));
                if (open != null) open.close();
                for (String file : new String[]{name + ".mca", name + ".mcz", name + ".mcz.tmp"}) Files.deleteIfExists(dir.resolve(file));
                ColdSaves.reload(dir);
                return null;
            } catch (IOException e) {
                return e.toString();
            }
        }).join();
        context.assertTrue(failed == null, "region " + rx + ", " + rz + " cleared before the test: " + failed);
        // nothing in these regions is loaded yet, so their entity and POI files aren't open
        for (String sub : new String[]{"entities", "poi"}) {
            try {
                Files.deleteIfExists(dir.getParent().resolve(sub).resolve(name + ".mca"));
            } catch (IOException e) {
                context.assertTrue(false, sub + " file of region " + rx + ", " + rz + " cleared before the test: " + e);
            }
        }
    }
}

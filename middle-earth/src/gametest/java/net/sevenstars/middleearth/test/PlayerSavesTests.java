package net.sevenstars.middleearth.test;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.advancement.AdvancementEntry;
import net.minecraft.advancement.AdvancementProgress;
import net.minecraft.advancement.AdvancementRewards;
import net.minecraft.advancement.PlayerAdvancementTracker;
import net.minecraft.advancement.criterion.CriterionProgress;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PlayerConfigEntry;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.stat.ServerStatHandler;
import net.minecraft.stat.Stats;
import net.minecraft.storage.NbtWriteView;
import net.minecraft.test.TestContext;
import net.minecraft.util.ErrorReporter;
import net.minecraft.util.WorldSavePath;
import net.sevenstars.middleearth.perf.playersave.PlayerFileWrite;
import net.sevenstars.middleearth.perf.playersave.PlayerFileWrites;
import net.sevenstars.middleearth.perf.playersave.PlayerSaveQueue;
import net.sevenstars.middleearth.perf.playersave.PlayerSaves;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Player files written off the server thread (PlayerSaves) hold exactly what vanilla would have written at the moment
 * of the save, whatever the player does afterwards:
 *  - a save through the server's own path writes vanilla's NBT and stats JSON, keeps .dat_old, and a login read in
 *    between returns the save; vanilla's three save methods still run to their end (so other mods' hooks on them
 *    still run); with playerSavesOffThread=false the same test checks vanilla's own path;
 *  - a newer write of a file replaces the waiting one and lands after a running one;
 *  - a stop with writes still queued loses none of them;
 *  - a reader waits out a running write and writes a waiting one itself, also while a stop is draining (a logout
 *    with a write pending, then a rejoin as the stop starts, must load that write, never the older file);
 *  - a failed write keeps the old file and is retried at stop.
 * Queue-level tests use their own queue and folder, with writes held on latches.
 */
public class PlayerSavesTests {
    private static final Logger LOG = LoggerFactory.getLogger("middle-earth/player-saves-test");
    private static final long HOLD_SECONDS = 10;
    private static final long BLOCKED_AT_LEAST_MS = 150;

    @GameTest(maxTicks = 400)
    public void managerSaveWritesTheSnapshot(TestContext context) throws Exception {
        MinecraftServer server = context.getWorld().getServer();
        PlayerManager manager = server.getPlayerManager();
        GameProfile profile = new GameProfile(UUID.randomUUID(), "saves_" + Long.toHexString(System.nanoTime() & 0xffffff));
        ServerPlayerEntity player = FakePlayer.get(context.getWorld(), profile);
        ServerStatHandler stats = manager.createStatHandler(player);
        PlayerAdvancementTracker advancements = manager.getAdvancementTracker(player);
        AdvancementEntry advancement = plainAdvancement(server, advancements);
        String criterion = openCriterion(advancements, advancement);

        player.getInventory().setStack(0, new ItemStack(Items.DIAMOND, 5));
        player.experienceLevel = 7;
        stats.setStat(player, Stats.CUSTOM.getOrCreateStat(Stats.JUMP), 5);
        // Fabric API refuses grantCriterion for fake players, so the criterion is set on the progress the save reads
        AdvancementProgress progress = advancements.getProgress(advancement);
        context.assertTrue(progress.obtain(criterion), "the criterion could not be set: " + advancement.id() + "/" + criterion);
        NbtCompound expectedData = vanillaNbt(player);
        String expectedStats = statsJson(stats);

        Path playerData = server.getSavePath(WorldSavePath.PLAYERDATA).resolve(profile.id() + ".dat");
        Path statsFile = server.getSavePath(WorldSavePath.STATS).resolve(profile.id() + ".json");
        Path advancementsFile = server.getSavePath(WorldSavePath.ADVANCEMENTS).resolve(profile.id() + ".json");
        long[] bodies = {PlayerSaves.bodiesRan(0), PlayerSaves.bodiesRan(1), PlayerSaves.bodiesRan(2)};
        save(manager, player);
        if (PlayerSaves.ON)
            for (int kind = 0; kind < bodies.length; kind++)
                context.assertTrue(PlayerSaves.bodiesRan(kind) == bodies[kind] + 1, "vanilla's save method " + kind + " did not run to its end");
        if (!PlayerSaves.ON)
            context.assertTrue(Files.exists(playerData) && Files.exists(statsFile) && Files.exists(advancementsFile), "vanilla's save did not write all three files");

        // everything after the save must stay out of the files
        player.getInventory().setStack(0, ItemStack.EMPTY);
        player.experienceLevel = 0;
        stats.setStat(player, Stats.CUSTOM.getOrCreateStat(Stats.JUMP), 99);
        progress.reset(criterion);

        Optional<NbtCompound> loaded = manager.loadPlayerData(new PlayerConfigEntry(profile.id(), profile.name()));
        context.assertTrue(loaded.isPresent() && loaded.get().getInt("XpLevel", -1) == 7, "the login read did not return the save");
        PlayerSaves.awaitWritten(statsFile);
        PlayerSaves.awaitWritten(advancementsFile);
        context.assertTrue(expectedData.equals(read(playerData)), "the player data file differs from vanilla's NBT at the save");
        context.assertTrue(expectedStats.equals(Files.readString(statsFile, StandardCharsets.UTF_8)), "the stats file differs from vanilla's JSON at the save");
        String advancementJson = Files.readString(advancementsFile, StandardCharsets.UTF_8);
        context.assertTrue(advancementJson.contains(advancement.id().toString()) && advancementJson.contains(criterion), "the advancements file lost the criterion granted before the save: " + advancement.id() + "/" + criterion + " in "
                        + advancementJson.substring(0, Math.min(400, advancementJson.length())));

        save(manager, player);
        PlayerSaves.awaitWritten(playerData);
        Path backup = playerData.resolveSibling(profile.id() + ".dat_old");
        context.assertTrue(Files.exists(backup) && expectedData.equals(read(backup)), "the second save did not keep the first as .dat_old");
        context.complete();
    }

    @GameTest
    public void newerSnapshotWins(TestContext context) throws Exception {
        Path dir = folder(context, "newer");
        Path file = dir.resolve("x.json");
        PlayerSaveQueue queue = new PlayerSaveQueue("ME Player Saver test");
        try {
            Held first = new Held(json(file, "first"));
            queue.submit(first);
            context.assertTrue(first.started.await(HOLD_SECONDS, TimeUnit.SECONDS), "the worker never took the first write");
            for (int i = 1; i <= 3; i++) queue.submit(json(file, "newer " + i));
            first.release.countDown();
            queue.flush();
            context.assertTrue(Files.readString(file).contains("newer 3"), "the newest write did not land last");
            long[] counts = queue.takeCounts();
            context.assertTrue(counts[0] == 2 && counts[1] == 2, "expected 2 written and 2 replaced, got " + counts[0] + " and " + counts[1]);
        } finally {
            queue.drainForStop();
        }
        context.complete();
    }

    @GameTest(maxTicks = 400)
    public void stopDrainLosesNothing(TestContext context) throws Exception {
        Path dir = folder(context, "drain");
        PlayerSaveQueue queue = new PlayerSaveQueue("ME Player Saver test");
        Held hold = new Held(json(dir.resolve("hold.json"), "hold"));
        queue.submit(hold);
        context.assertTrue(hold.started.await(HOLD_SECONDS, TimeUnit.SECONDS), "the worker never took the held write");
        List<NbtCompound> expected = new ArrayList<>();
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            ServerPlayerEntity player = FakePlayer.get(context.getWorld(), new GameProfile(UUID.randomUUID(), "drain_" + i));
            player.experienceLevel = i;
            ids.add(player.getUuid());
            expected.add(vanillaNbt(player));
            queue.submit(PlayerFileWrites.playerData(dir, player));
            queue.submit(json(dir.resolve("stats_" + i + ".json"), "stats " + i));
            queue.submit(json(dir.resolve("adv_" + i + ".json"), "adv " + i));
        }
        releaseLater(hold, 50);
        queue.drainForStop();
        for (int i = 0; i < 20; i++) {
            context.assertTrue(expected.get(i).equals(read(dir.resolve(ids.get(i) + ".dat"))), "player " + i + " data lost or changed at stop");
            context.assertTrue(Files.readString(dir.resolve("stats_" + i + ".json")).contains("stats " + i), "stats " + i + " lost at stop");
            context.assertTrue(Files.readString(dir.resolve("adv_" + i + ".json")).contains("adv " + i), "advancements " + i + " lost at stop");
        }
        context.complete();
    }

    @GameTest(maxTicks = 400)
    public void rejoinDuringStopLoadsTheNewestSave(TestContext context) throws Exception {
        Path dir = folder(context, "rejoin");
        ServerPlayerEntity player = FakePlayer.get(context.getWorld(), new GameProfile(UUID.randomUUID(), "rejoin"));
        player.experienceLevel = 1;
        PlayerFileWrite older = PlayerFileWrites.playerData(dir, player);
        context.assertTrue(older.write(), "could not write the older file");
        player.experienceLevel = 2;
        NbtCompound newest = vanillaNbt(player);
        Path file = older.target();

        // the logout's write waits behind another; the stop starts draining; the rejoin reads
        PlayerSaveQueue queue = new PlayerSaveQueue("ME Player Saver test");
        Held hold = new Held(json(dir.resolve("other.json"), "other"));
        queue.submit(hold);
        context.assertTrue(hold.started.await(HOLD_SECONDS, TimeUnit.SECONDS), "the worker never took the held write");
        queue.submit(PlayerFileWrites.playerData(dir, player));
        Thread stop = new Thread(queue::drainForStop, "player saves test stop");
        stop.start();
        queue.awaitWritten(file);
        context.assertTrue(newest.equals(read(file)), "a rejoin during the stop read the older file");
        hold.release.countDown();
        stop.join(TimeUnit.SECONDS.toMillis(HOLD_SECONDS));

        // a write that is running: the read waits for it
        player.experienceLevel = 3;
        NbtCompound third = vanillaNbt(player);
        PlayerSaveQueue second = new PlayerSaveQueue("ME Player Saver test");
        try {
            Held running = new Held(PlayerFileWrites.playerData(dir, player));
            second.submit(running);
            context.assertTrue(running.started.await(HOLD_SECONDS, TimeUnit.SECONDS), "the worker never took the running write");
            releaseLater(running, 2 * BLOCKED_AT_LEAST_MS);
            long start = System.nanoTime();
            second.awaitWritten(file);
            long waitedMs = (System.nanoTime() - start) / 1_000_000;
            context.assertTrue(waitedMs >= BLOCKED_AT_LEAST_MS, "the read did not wait for the running write (" + waitedMs + " ms)");
            context.assertTrue(third.equals(read(file)), "the read after a running write did not see it");
        } finally {
            second.drainForStop();
        }
        context.complete();
    }

    @GameTest(maxTicks = 400)
    public void failureKeepsTheOldFileAndRetriesAtStop(TestContext context) throws Exception {
        Path dir = folder(context, "failure");
        ServerPlayerEntity player = FakePlayer.get(context.getWorld(), new GameProfile(UUID.randomUUID(), "failure"));
        player.experienceLevel = 4;
        PlayerFileWrite oldWrite = PlayerFileWrites.playerData(dir, player);
        context.assertTrue(oldWrite.write(), "could not write the old file");
        NbtCompound old = read(oldWrite.target());
        player.experienceLevel = 5;
        NbtCompound newer = vanillaNbt(player);

        PlayerSaveQueue queue = new PlayerSaveQueue("ME Player Saver test");
        Failing failing = new Failing(PlayerFileWrites.playerData(dir, player));
        queue.submit(failing);
        queue.flush();
        context.assertTrue(old.equals(read(oldWrite.target())), "a failed write changed the old file");
        context.assertTrue(queue.takeCounts()[2] == 1, "the failure was not counted");
        failing.fail.set(false);
        queue.drainForStop();
        context.assertTrue(newer.equals(read(oldWrite.target())), "the failed write was not retried at stop");

        PlayerFileWrite nowhere = PlayerFileWrites.playerData(dir.resolve("missing"), player);
        context.assertTrue(!nowhere.write(), "a write into a missing folder did not report failure");
        context.complete();
    }

    // a write that waits on a latch before writing
    private static final class Held implements PlayerFileWrite {
        final PlayerFileWrite inner;
        final CountDownLatch started = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);

        Held(PlayerFileWrite inner) {
            this.inner = inner;
        }

        @Override
        public Path target() {
            return inner.target();
        }

        @Override
        public boolean write() {
            started.countDown();
            try {
                if (!release.await(HOLD_SECONDS, TimeUnit.SECONDS)) LOG.warn("held write released by timeout");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return inner.write();
        }
    }

    // a write that throws while fail is set
    private static final class Failing implements PlayerFileWrite {
        final PlayerFileWrite inner;
        final AtomicBoolean fail = new AtomicBoolean(true);

        Failing(PlayerFileWrite inner) {
            this.inner = inner;
        }

        @Override
        public Path target() {
            return inner.target();
        }

        @Override
        public boolean write() {
            if (fail.get()) throw new IllegalStateException("test failure");
            return inner.write();
        }
    }

    private static void releaseLater(Held held, long delayMs) {
        Thread releaser = new Thread(() -> {
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            held.release.countDown();
        }, "player saves test release");
        releaser.setDaemon(true);
        releaser.start();
    }

    private static PlayerFileWrite json(Path file, String text) {
        return PlayerFileWrites.stats(file, text);
    }

    private static NbtCompound vanillaNbt(ServerPlayerEntity player) {
        try (ErrorReporter.Logging reporter = new ErrorReporter.Logging(player.getErrorReporterContext(), LOG)) {
            NbtWriteView view = NbtWriteView.create(reporter, player.getRegistryManager());
            player.writeData(view);
            return view.getNbt().copy();
        }
    }

    private static NbtCompound read(Path file) {
        try {
            return NbtIo.readCompressed(file, NbtSizeTracker.ofUnlimitedBytes());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // the stats JSON as vanilla's save writes it, through its own private codec and Gson
    private static String statsJson(ServerStatHandler stats) throws ReflectiveOperationException {
        Method asString = ServerStatHandler.class.getDeclaredMethod("asString");
        asString.setAccessible(true);
        Field gsonField = ServerStatHandler.class.getDeclaredField("GSON");
        gsonField.setAccessible(true);
        Gson gson = (Gson) gsonField.get(null);
        StringWriter out = new StringWriter();
        try {
            gson.toJson((JsonElement) asString.invoke(stats), gson.newJsonWriter(out));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toString();
    }

    private static void save(PlayerManager manager, ServerPlayerEntity player) throws ReflectiveOperationException {
        Method save = PlayerManager.class.getDeclaredMethod("savePlayerData", ServerPlayerEntity.class);
        save.setAccessible(true);
        save.invoke(manager, player);
    }

    // an advancement with criteria and no rewards, so granting it changes nothing but its progress
    // one with no rewards and a criterion this player hasn't obtained yet, so setting it changes the saved progress
    private static AdvancementEntry plainAdvancement(MinecraftServer server, PlayerAdvancementTracker tracker) {
        for (AdvancementEntry entry : server.getAdvancementLoader().getAdvancements()) {
            if (AdvancementRewards.NONE.equals(entry.value().rewards()) && openCriterion(tracker, entry) != null) return entry;
        }
        throw new IllegalStateException("no advancement without rewards and with an open criterion");
    }

    private static String openCriterion(PlayerAdvancementTracker tracker, AdvancementEntry entry) {
        AdvancementProgress progress = tracker.getProgress(entry);
        for (String name : entry.value().criteria().keySet()) {
            CriterionProgress criterion = progress.getCriterionProgress(name);
            if (criterion != null && !criterion.isObtained()) return name;
        }
        return null;
    }

    private static Path folder(TestContext context, String name) throws IOException {
        Path dir = context.getWorld().getServer().getSavePath(WorldSavePath.ROOT).resolve("me_player_save_tests").resolve(name + "_" + System.nanoTime());
        Files.createDirectories(dir);
        return dir;
    }
}

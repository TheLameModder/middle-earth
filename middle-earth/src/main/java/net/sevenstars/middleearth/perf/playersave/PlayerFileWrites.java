package net.sevenstars.middleearth.perf.playersave;

import net.minecraft.advancement.PlayerAdvancementTracker;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.stat.ServerStatHandler;
import net.minecraft.storage.NbtWriteView;
import net.minecraft.util.ErrorReporter;
import net.minecraft.util.path.PathUtil;
import net.minecraft.util.Util;
import net.minecraft.world.PlayerSaveHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The player files vanilla writes, holding what vanilla built and written with vanilla's own steps: player data
 * through a temp file and backupAndReplace (keeping .dat_old), stats and advancements as text in place. Failures log
 * under vanilla's loggers with vanilla's messages, and the old file stays.
 */
public final class PlayerFileWrites {
    private static final Logger PLAYER_DATA_LOG = LoggerFactory.getLogger(PlayerSaveHandler.class);
    private static final Logger STATS_LOG = LoggerFactory.getLogger(ServerStatHandler.class);
    private static final Logger ADVANCEMENTS_LOG = LoggerFactory.getLogger(PlayerAdvancementTracker.class);

    private PlayerFileWrites() {
    }

    /** The player data vanilla built, copied so nothing that keeps a live compound in the player can change the file. */
    public static PlayerFileWrite playerData(Path playerDataDir, String uuid, String name, NbtCompound built) {
        return new PlayerDataWrite(playerDataDir, uuid, name, built.copy());
    }

    /** What savePlayerData would build for this player now; for tests and tools. Server thread. */
    public static PlayerFileWrite playerData(Path playerDataDir, PlayerEntity player) {
        try (ErrorReporter.Logging reporter = new ErrorReporter.Logging(player.getErrorReporterContext(), PLAYER_DATA_LOG)) {
            NbtWriteView view = NbtWriteView.create(reporter, player.getRegistryManager());
            player.writeData(view);
            return playerData(playerDataDir, player.getUuidAsString(), player.getStringifiedName(), view.getNbt());
        }
    }

    public static PlayerFileWrite stats(Path path, String text) {
        return new TextWrite(path, text, STATS_LOG, "Couldn't save stats to {}");
    }

    public static PlayerFileWrite advancements(Path path, String text) {
        return new TextWrite(path, text, ADVANCEMENTS_LOG, "Couldn't save player advancements to {}");
    }

    /** A writer that keeps what vanilla writes to a stats or advancements file and queues it when vanilla closes it. */
    public static Writer queuedText(Path path, boolean stats) {
        return new Writer() {
            private final StringBuilder text = new StringBuilder();
            private boolean closed;

            @Override
            public void write(char[] chars, int offset, int length) {
                text.append(chars, offset, length);
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
                if (closed) return;
                closed = true;
                PlayerSaves.submit(stats ? stats(path, text.toString()) : advancements(path, text.toString()));
            }
        };
    }

    record PlayerDataWrite(Path dir, String uuid, String name, NbtCompound nbt) implements PlayerFileWrite {
        @Override
        public Path target() {
            return dir.resolve(uuid + ".dat");
        }

        @Override
        public boolean write() {
            try {
                Path temp = Files.createTempFile(dir, uuid + "-", ".dat");
                NbtIo.writeCompressed(nbt, temp);
                return Util.backupAndReplace(target(), temp, dir.resolve(uuid + ".dat_old"), false);
            } catch (IOException | RuntimeException e) {
                PLAYER_DATA_LOG.warn("Failed to save player data for {}", name);
                return false;
            }
        }
    }

    // vanilla opens these with newBufferedWriter in UTF-8 (create, truncate, write); writeString does the same
    record TextWrite(Path target, String text, Logger log, String failure) implements PlayerFileWrite {
        @Override
        public boolean write() {
            try {
                PathUtil.createDirectories(target.getParent());
                Files.writeString(target, text, StandardCharsets.UTF_8);
                return true;
            } catch (IOException e) {
                log.error(failure, target, e);
                return false;
            }
        }
    }
}

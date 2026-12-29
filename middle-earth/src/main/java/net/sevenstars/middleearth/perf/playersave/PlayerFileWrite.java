package net.sevenstars.middleearth.perf.playersave;

import java.nio.file.Path;

/** One player file, built on the server thread and written later. */
public interface PlayerFileWrite {
    /** The file this replaces. */
    Path target();

    /** Writes the file; false when it failed (already logged). */
    boolean write();
}

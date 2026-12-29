package net.sevenstars.middleearth.perf.collision;

/**
 * A chunk section's count of block writes, raised on every setBlockState. On the server every write to a section's
 * blocks goes through that method (worldgen, structures, pistons, players and commands alike), and a section read from
 * disk or made fresh is a new object, so a section with the same identity and count still holds the same blocks. Written
 * by the thread that owns the chunk; read on the server thread only once the chunk is loaded.
 */
public interface SectionWrites {
    int middleearth$writes();
}

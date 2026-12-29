package net.sevenstars.middleearth.perf;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

/**
 * Times each stage of a chunk save, for finding where save time goes: the copy on the server thread, the wait for a
 * saver thread, building the save data and compressing it on the saver threads, the wait for the disk thread (from
 * the hand-off until its write starts, counted from the chunk's first hand-off not yet written), the region-file write
 * and the explicit force to disk on the disk thread. When saves back up, the time shows in the two waits.
 * With sync-chunk-writes on, region files open for synchronous writes, so each write includes its own force; comparing
 * runs with it on and off separates the two. Writes of entity and point-of-interest data are timed apart from chunk
 * writes, and chunks the saver threads did not compress (the disk thread then encodes them the vanilla way) are
 * counted. Each stage logs its count, mean, p95, worst and busy share (thread time per wall second) on the serverStats
 * line. The p95 comes from power-of-two buckets starting at 8 us, so it is given as the bucket's edge, within a factor
 * of two. A player's whole save on the server thread is timed as one more stage. Off unless saveTimers=true in the
 * perf settings; when off, the copy, write and force timers are not applied.
 */
public final class SaveStageTimers {
    public static final boolean ENABLED = PerfSettings.flag("saveTimers", false);

    public enum Stage {
        COPY("copy"), WAIT_SAVER("wait for saver"), BUILD("build"), COMPRESS("compress"), WAIT_DISK("wait for disk"),
        WRITE("write"), WRITE_OTHER("write entities+poi"), FORCE("force"), PLAYER_SAVE("player save");

        private final String label;
        private final LongAdder count = new LongAdder();
        private final LongAdder nanos = new LongAdder();
        private final AtomicLong worst = new AtomicLong();
        private final LongAdder[] buckets = new LongAdder[BUCKETS];

        Stage(String label) {
            this.label = label;
            for (int i = 0; i < BUCKETS; i++) buckets[i] = new LongAdder();
        }
    }

    // bucket i holds times under 8 us << i; the last also holds everything longer (past half a minute)
    private static final int BUCKETS = 24;
    private static final int BUCKET_SHIFT = 13;
    private static final int P95_PERMILLE = 950;
    // chunks handed to the disk thread and not yet written, by position, with the time of the first hand-off
    private static final ConcurrentHashMap<Long, Long> HANDED_OFF = new ConcurrentHashMap<>();
    private static final int HANDED_OFF_LIMIT = 1 << 16;
    // clears of the map at its limit: nonzero means hand-offs that never reached a write, or keys that don't match
    private static final LongAdder HANDED_OFF_CLEARS = new LongAdder();

    private static final LongAdder DISK_ENCODED = new LongAdder();
    private static final Stage[] STAGES = Stage.values();
    private static long windowStart = System.nanoTime();

    private SaveStageTimers() {
    }

    /** The clock for end, or 0 while the timers are off. */
    public static long start() {
        return ENABLED ? System.nanoTime() : 0L;
    }

    public static void end(Stage stage, long start) {
        if (!ENABLED) return;
        long took = System.nanoTime() - start;
        stage.count.increment();
        stage.nanos.add(took);
        stage.worst.accumulateAndGet(took, Math::max);
        stage.buckets[bucket(took)].increment();
    }

    /** The histogram bucket a time falls in. */
    public static int bucket(long nanos) {
        return Math.min(BUCKETS - 1, 64 - Long.numberOfLeadingZeros(Math.max(0, nanos) >>> BUCKET_SHIFT));
    }

    /** A chunk was handed to the disk thread; its wait runs from the first hand-off not yet written. */
    public static void handedToDisk(long chunkPos) {
        if (!ENABLED) return;
        if (HANDED_OFF.size() >= HANDED_OFF_LIMIT) {
            HANDED_OFF.clear();
            HANDED_OFF_CLEARS.increment();
        }
        HANDED_OFF.putIfAbsent(chunkPos, System.nanoTime());
    }

    /** The disk thread starts writing a chunk. */
    public static void diskWriteStarts(long chunkPos) {
        if (!ENABLED) return;
        Long since = HANDED_OFF.remove(chunkPos);
        if (since != null) end(Stage.WAIT_DISK, since);
    }

    /** A chunk reached the disk thread without precompressed bytes. */
    public static void diskEncoded() {
        if (ENABLED) DISK_ENCODED.increment();
    }

    /** The stages since the last call; from the server thread with the stats line. Empty while the timers are off. */
    public static String describeAndReset() {
        if (!ENABLED) return "";
        long now = System.nanoTime();
        double wallNanos = Math.max(1, now - windowStart);
        windowStart = now;
        StringBuilder out = new StringBuilder(", save stages");
        for (Stage stage : STAGES) {
            long count = stage.count.sumThenReset();
            long nanos = stage.nanos.sumThenReset();
            long worst = stage.worst.getAndSet(0);
            long[] counts = new long[BUCKETS];
            for (int i = 0; i < BUCKETS; i++) counts[i] = stage.buckets[i].sumThenReset();
            out.append(' ').append(stage.label).append(' ').append(count);
            if (count > 0) {
                out.append(" (mean ").append(millis((double) nanos / count)).append(" ms, p95 ").append(p95(counts))
                        .append(", worst ").append(millis(worst))
                        .append(" ms, busy ").append(Math.round(nanos / wallNanos * 100) / 100.0).append(')');
            }
            out.append(',');
        }
        out.append(" disk-encoded ").append(DISK_ENCODED.sumThenReset()).append(", disk-wait map cleared ").append(HANDED_OFF_CLEARS.sum());
        return out.toString();
    }

    /** The edge of the bucket holding the 95th percentile, as logged. */
    public static String p95(long[] counts) {
        long total = 0;
        for (long c : counts) total += c;
        long want = (total * P95_PERMILLE + 999) / 1000, seen = 0;
        for (int i = 0; i < counts.length; i++) {
            seen += counts[i];
            if (seen >= want) return i == counts.length - 1 ? "over " + millis((double) (1L << BUCKET_SHIFT << (i - 1))) + " ms"
                    : "under " + millis((double) (1L << BUCKET_SHIFT << i)) + " ms";
        }
        return "n/a";
    }

    private static double millis(double nanos) {
        return Math.round(nanos / 10_000.0) / 100.0;
    }
}

package net.sevenstars.middleearth.perf;

import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

/**
 * Cost of layered light snapshots, for weighing the layer limit: lookups, layers checked per lookup, a sampled
 * time per lookup, and the entries publishes copied against what one merged change map would have copied.
 * Counts only under -Dmiddleearth.genStats=true; otherwise every hook is a constant-false branch.
 */
public final class LightStats {
    public static final boolean ON = Boolean.getBoolean("middleearth.genStats");
    // one lookup in this many is timed
    private static final int SAMPLE_MASK = 255;

    private static final LongAdder GETS = new LongAdder();
    private static final LongAdder PROBES = new LongAdder();
    private static final LongAdder SAMPLED = new LongAdder();
    private static final LongAdder SAMPLED_NANOS = new LongAdder();
    private static final LongAdder COPIED = new LongAdder();
    private static final LongAdder MERGED_WOULD_COPY = new LongAdder();
    // rare events, counted whether or not the stats are on: a light map flattened, a snapshot read with no sharded form
    private static final LongAdder FLATTENED = new LongAdder();
    private static final LongAdder SNAPSHOT_ITERATIONS = new LongAdder();
    // full copies of a live map: off the publish path, so none are expected
    private static final LongAdder LIVE_CLONES = new LongAdder();
    // sky column map publishes: columns copied, and directory entries copied with them
    private static final LongAdder COLUMNS_COPIED = new LongAdder();
    private static final LongAdder COLUMN_DIRECTORY_COPIED = new LongAdder();
    // per region publish: rebuilds, layers and folds, the changes they carried and the rebuild point in use
    public static final int REBUILD = 0, LAYER = 1, FOLD = 2;
    private static final LongAdder[] REGION_PUBLISHES = {new LongAdder(), new LongAdder(), new LongAdder()};
    private static final LongAdder REGION_CHANGES = new LongAdder();
    private static final LongAdder REBUILD_POINT_SUM = new LongAdder();
    private static final AtomicLong REBUILD_POINT_MAX = new AtomicLong();
    private static final LongAdder REBUILT_DISTINCT = new LongAdder();
    private static final LongAdder REBUILT_TOTAL = new LongAdder();
    // sky column map lookups, a sampled time each
    private static final LongAdder COLUMN_GETS = new LongAdder();
    private static final LongAdder COLUMN_SAMPLED = new LongAdder();
    private static final LongAdder COLUMN_SAMPLED_NANOS = new LongAdder();
    private static final ThreadLocal<int[]> CALLS = ThreadLocal.withInitial(() -> new int[1]);

    private LightStats() {
    }

    /** Whether this lookup is one of the timed ones. */
    public static boolean sample() {
        int[] calls = CALLS.get();
        return (++calls[0] & SAMPLE_MASK) == 0;
    }

    public static void lookup(int layersChecked, long sampledNanos) {
        GETS.increment();
        PROBES.add(layersChecked);
        if (sampledNanos >= 0) {
            SAMPLED.increment();
            SAMPLED_NANOS.add(sampledNanos);
        }
    }

    /** One publish copied this many entries; a single merged change map would have copied up to wouldCopy. */
    public static void publish(int copied, int wouldCopy) {
        COPIED.add(copied);
        MERGED_WOULD_COPY.add(wouldCopy);
    }

    /** One sky column map publish copied this many columns, and a directory of this many regions. */
    public static void columnPublish(int columns, int regions) {
        COLUMNS_COPIED.add(columns);
        COLUMN_DIRECTORY_COPIED.add(regions);
    }

    /** A region's publish layered or folded n changes, with this rebuild point. */
    public static void regionPublish(int kind, int changes, int rebuildPoint) {
        REGION_PUBLISHES[kind].increment();
        REGION_CHANGES.add(changes);
        REBUILD_POINT_SUM.add(rebuildPoint);
        REBUILD_POINT_MAX.accumulateAndGet(rebuildPoint, Math::max);
    }

    /** A region was rebuilt (a shard of this size copied) after this many distinct of this many total changes. */
    public static void rebuilt(int shardSize, int distinct, int total) {
        REGION_PUBLISHES[REBUILD].increment();
        REBUILT_DISTINCT.add(distinct);
        REBUILT_TOTAL.add(total);
    }

    /** A sky column lookup, with its time when sampledNanos is not -1. */
    public static void columnLookup(long sampledNanos) {
        COLUMN_GETS.increment();
        if (sampledNanos >= 0) {
            COLUMN_SAMPLED.increment();
            COLUMN_SAMPLED_NANOS.add(sampledNanos);
        }
    }

    /** A light map met a call with no sharded form and became one table (see ShardedNibbleMap). */
    public static void flattened() {
        FLATTENED.increment();
    }

    /** A sharded snapshot was read in a way it serves from a plain copy (see ShardedSnapshot). */
    public static void snapshotIteration() {
        SNAPSHOT_ITERATIONS.increment();
    }

    /** A live sharded light map was copied whole (clone). */
    public static void liveCloned() {
        LIVE_CLONES.increment();
    }

    /** The window's figures per second, then cleared; the flatten and snapshot-copy counts are totals since start. */
    public static String describeAndReset(double seconds) {
        long gets = GETS.sumThenReset(), probes = PROBES.sumThenReset(), sampled = SAMPLED.sumThenReset();
        long nanos = SAMPLED_NANOS.sumThenReset(), copied = COPIED.sumThenReset(), would = MERGED_WOULD_COPY.sumThenReset();
        return "light gets " + Math.round(gets / seconds) + "/s (" + (gets == 0 ? 0 : Math.round(probes * 100.0 / gets) / 100.0)
                + " layers, " + (sampled == 0 ? 0 : nanos / sampled) + " ns), copied " + Math.round(copied / seconds)
                + "/s against up to " + Math.round(would / seconds) + "/s merged, sky columns copied " + Math.round(COLUMNS_COPIED.sumThenReset() / seconds)
                + "/s (directory " + Math.round(COLUMN_DIRECTORY_COPIED.sumThenReset() / seconds) + "/s), light maps flattened " + FLATTENED.sum()
                + ", snapshot copies " + SNAPSHOT_ITERATIONS.sum() + ", live map copies " + LIVE_CLONES.sum() + ", " + regions(seconds) + ", " + columns(seconds);
    }

    private static String regions(double seconds) {
        long rebuilds = REGION_PUBLISHES[REBUILD].sumThenReset(), layers = REGION_PUBLISHES[LAYER].sumThenReset(), folds = REGION_PUBLISHES[FOLD].sumThenReset();
        long changes = REGION_CHANGES.sumThenReset(), points = REBUILD_POINT_SUM.sumThenReset(), kept = layers + folds;
        long distinct = REBUILT_DISTINCT.sumThenReset(), total = REBUILT_TOTAL.sumThenReset();
        return "regions rebuilt " + Math.round(rebuilds / seconds) + "/s, layered " + Math.round(layers / seconds) + "/s, folded "
                + Math.round(folds / seconds) + "/s (changes per layered region " + (kept == 0 ? 0 : Math.round(changes * 10.0 / kept) / 10.0)
                + ", rebuild point mean " + (kept == 0 ? 0 : points / kept) + " max " + REBUILD_POINT_MAX.getAndSet(0)
                + ", distinct at rebuild " + (total == 0 ? 0 : Math.round(distinct * 100.0 / total)) + "%)";
    }

    private static String columns(double seconds) {
        long gets = COLUMN_GETS.sumThenReset(), sampled = COLUMN_SAMPLED.sumThenReset(), nanos = COLUMN_SAMPLED_NANOS.sumThenReset();
        return "sky column gets " + Math.round(gets / seconds) + "/s (" + (sampled == 0 ? 0 : nanos / sampled) + " ns)";
    }
}

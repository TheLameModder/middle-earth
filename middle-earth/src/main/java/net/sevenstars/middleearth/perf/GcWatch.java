package net.sevenstars.middleearth.perf;

import com.sun.management.GarbageCollectionNotificationInfo;

import javax.management.NotificationEmitter;
import javax.management.openmbean.CompositeData;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.concurrent.atomic.AtomicLong;

/**
 * What the garbage collector is doing, for the lane controllers: its share of wall time, and how many collections
 * were forced by threads holding the JNI critical lock (GCLocker-initiated). Also each collection's pause and cause,
 * for the client's per-frame stats. These come from the collector's own notifications, which arrive on the JVM's
 * notification thread; the listener only bumps counters.
 */
public final class GcWatch {
    private static final GarbageCollectorMXBean[] GCS = ManagementFactory.getGarbageCollectorMXBeans().toArray(new GarbageCollectorMXBean[0]);
    private static final AtomicLong LOCKER_COLLECTIONS = new AtomicLong();
    private static final String LOCKER_CAUSE = "GCLocker";
    private static final AtomicLong PERIODIC_COLLECTIONS = new AtomicLong();
    private static final String PERIODIC_CAUSE = "G1 Periodic Collection";
    private static final AtomicLong COLLECTIONS = new AtomicLong();
    private static final AtomicLong PAUSE_MICROS = new AtomicLong();
    private static volatile String lastCause = "";

    static {
        for (GarbageCollectorMXBean gc : GCS) {
            if (gc instanceof NotificationEmitter emitter) emitter.addNotificationListener((n, handback) -> {
                if (!GarbageCollectionNotificationInfo.GARBAGE_COLLECTION_NOTIFICATION.equals(n.getType())
                        || !(n.getUserData() instanceof CompositeData data)) return;
                GarbageCollectionNotificationInfo info = GarbageCollectionNotificationInfo.from(data);
                String cause = info.getGcCause();
                if (cause.startsWith(LOCKER_CAUSE)) LOCKER_COLLECTIONS.incrementAndGet();
                if (PERIODIC_CAUSE.equals(cause)) PERIODIC_COLLECTIONS.incrementAndGet();
                // G1's concurrent bean reports its Remark and Cleanup pauses here too, so every duration is a pause
                lastCause = cause;
                PAUSE_MICROS.addAndGet(info.getGcInfo().getDuration() * 1000L);
                COLLECTIONS.incrementAndGet();
            }, null, null);
        }
    }

    private GcWatch() {
    }

    /** GCLocker-initiated collections since the JVM started (as far as this class has seen). */
    public static long lockerCollections() {
        return LOCKER_COLLECTIONS.get();
    }

    /** G1's periodic background collections since the JVM started (as far as this class has seen). */
    public static long periodicCollections() {
        return PERIODIC_COLLECTIONS.get();
    }

    /** Collections seen since the JVM started. */
    public static long collections() {
        return COLLECTIONS.get();
    }

    /** Their pauses added up, in microseconds (the collector reports whole milliseconds). */
    public static long pauseMicros() {
        return PAUSE_MICROS.get();
    }

    /** The cause of the latest collection, such as "G1 Evacuation Pause" or "Metadata GC Threshold"; empty before one. */
    public static String lastCause() {
        return lastCause;
    }

    /** One caller's view: each sample covers the time since that caller's previous sample. Not thread-safe. */
    public static final class Window {
        private long lastGcMillis = -1, lastAt, lastLocker;
        private double share;
        private long locker;

        /** Takes a sample; allocates nothing. */
        public void sample() {
            long total = 0;
            for (GarbageCollectorMXBean gc : GCS) {
                long t = gc.getCollectionTime();
                if (t > 0) total += t;
            }
            long now = System.nanoTime() / 1_000_000L;
            long lockerNow = LOCKER_COLLECTIONS.get();
            share = lastGcMillis >= 0 && now > lastAt ? Math.min(1, (total - lastGcMillis) / (double) (now - lastAt)) : 0;
            locker = lastGcMillis >= 0 ? lockerNow - lastLocker : 0;
            lastGcMillis = total;
            lastAt = now;
            lastLocker = lockerNow;
        }

        /** The collector's share of wall time over the last sample. */
        public double gcShare() {
            return share;
        }

        /** GCLocker-initiated collections over the last sample. */
        public long lockerCollections() {
            return locker;
        }
    }
}

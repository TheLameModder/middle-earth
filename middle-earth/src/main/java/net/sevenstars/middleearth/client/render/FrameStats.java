package net.sevenstars.middleearth.client.render;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.sevenstars.middleearth.client.settings.FrameEvent;
import net.sevenstars.middleearth.perf.GcWatch;

import java.lang.management.ManagementFactory;

/**
 * What one frame cost besides its time, for the Frame event and the F3 page: GPU uploads (section meshes and far-view
 * tiles, by count and bytes, and the time spent running section uploads), the rebuild queue, the bytes the render
 * thread allocated (all of it, and inside our own draw passes alone), the garbage-collector pauses that ended during the frame, and what Hi-Z hid. Sources add to the
 * open frame; FrameGovernor closes it at the start of the next. Render thread only, and allocation-free.
 */
@Environment(EnvType.CLIENT)
public final class FrameStats {
    private static final com.sun.management.ThreadMXBean THREADS = allocationCounter();

    private static int sectionUploads, farUploads;
    private static long sectionUploadBytes, farUploadBytes, sectionUploadNanos;
    private static long allocAt = -1, gcSeen = -1, gcMicrosAt, ownAllocated;

    // the last closed frame
    private static int lastSectionUploads, lastFarUploads, lastGcCount;
    private static long lastSectionUploadBytes, lastFarUploadBytes, lastSectionUploadNanos, lastAllocated = -1, lastOwnAllocated = -1, lastGcMicros;
    private static String lastGcCause = "";

    private FrameStats() {
    }

    private static com.sun.management.ThreadMXBean allocationCounter() {
        if (!(ManagementFactory.getThreadMXBean() instanceof com.sun.management.ThreadMXBean bean)) return null;
        if (!bean.isThreadAllocatedMemorySupported() || !bean.isThreadAllocatedMemoryEnabled()) return null;
        return bean;
    }

    /** A run of section uploads: how many ran and how long they took. */
    public static void sectionUploads(int count, long nanos) {
        sectionUploads += count;
        sectionUploadNanos += nanos;
    }

    /** Bytes written into a section's vertex or index buffer. */
    public static void sectionUploadBytes(long bytes) {
        sectionUploadBytes += bytes;
    }

    /** A far-view tile uploaded, with all its buffers' bytes. */
    public static void farUpload(long bytes) {
        farUploads++;
        farUploadBytes += bytes;
    }

    /** Opens a span of our own draw code whose allocation is counted; pass the result to spanEnd. */
    public static long spanStart() {
        return THREADS != null ? THREADS.getCurrentThreadAllocatedBytes() : 0;
    }

    public static void spanEnd(long start) {
        if (THREADS != null) ownAllocated += THREADS.getCurrentThreadAllocatedBytes() - start;
    }

    /** Called once at the start of each frame: closes the frame before it. */
    public static void closeFrame() {
        lastSectionUploads = sectionUploads;
        lastSectionUploadBytes = sectionUploadBytes;
        lastSectionUploadNanos = sectionUploadNanos;
        lastFarUploads = farUploads;
        lastFarUploadBytes = farUploadBytes;
        sectionUploads = farUploads = 0;
        sectionUploadBytes = farUploadBytes = sectionUploadNanos = 0;
        if (THREADS != null) {
            long now = THREADS.getCurrentThreadAllocatedBytes();
            lastAllocated = allocAt < 0 ? -1 : now - allocAt;
            lastOwnAllocated = allocAt < 0 ? -1 : ownAllocated;
            allocAt = now;
            ownAllocated = 0;
        }
        long seen = GcWatch.collections(), micros = GcWatch.pauseMicros();
        lastGcCount = gcSeen < 0 ? 0 : (int) (seen - gcSeen);
        lastGcMicros = gcSeen < 0 ? 0 : micros - gcMicrosAt;
        lastGcCause = lastGcCount > 0 ? GcWatch.lastCause() : "";
        gcSeen = seen;
        gcMicrosAt = micros;
    }

    /** Bytes the render thread allocated during the last frame, or -1 where the JVM can't tell. */
    public static long allocatedLastFrame() {
        return lastAllocated;
    }

    /** Of those, the bytes allocated inside our draw passes (terrain batches, far view), or -1 where the JVM can't tell. */
    public static long ownAllocatedLastFrame() {
        return lastOwnAllocated;
    }

    public static void fill(FrameEvent e) {
        e.sectionUploads = lastSectionUploads;
        e.sectionUploadBytes = lastSectionUploadBytes;
        e.sectionUploadNs = lastSectionUploadNanos;
        e.farUploads = lastFarUploads;
        e.farUploadBytes = lastFarUploadBytes;
        e.rebuildsInFlight = RebuildBudget.inFlight();
        e.allocatedBytes = lastAllocated;
        e.ownDrawAllocatedBytes = lastOwnAllocated;
        e.gcCount = lastGcCount;
        e.gcPauseUs = lastGcMicros;
        e.gcCause = lastGcCause;
        e.terrainDrawCalls = SectionDraws.callsLastFrame();
        e.terrainSectionLayers = SectionDraws.sectionsLastFrame();
        e.hiZSections = HiZ.hiddenSections();
        e.hiZEntities = HiZ.hiddenEntities();
        e.hiZBlockEntities = HiZ.hiddenBlockEntities();
        e.entitiesCulled = EntityCulling.culledLastFrame();
    }

    /** F3 line: the last frame's uploads and render-thread allocation. */
    public static String line() {
        String alloc = lastAllocated < 0 ? "n/a" : lastAllocated / 1024 + " KB (our draw passes " + lastOwnAllocated + " B)";
        return "ME frame: " + lastSectionUploads + " section uploads (" + lastSectionUploadBytes / 1024 + " KB, "
                + lastSectionUploadNanos / 1000 + " us), " + lastFarUploads + " far tiles (" + lastFarUploadBytes / 1024
                + " KB), render thread allocated " + alloc;
    }
}

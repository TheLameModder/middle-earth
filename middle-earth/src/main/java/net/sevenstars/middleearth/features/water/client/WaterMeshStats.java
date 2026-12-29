package net.sevenstars.middleearth.features.water.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.util.concurrent.atomic.LongAdder;

/**
 * What water costs chunk meshing, for the F3 screen while GPU Timings is on: the mean time a section build takes and
 * the part of it spent meshing fluids, over the sections built since the Water setting last turned meshing on or off
 * (which re-meshes the world, so each reading is one setting's). Builder threads add to it; timing only runs while on.
 */
@Environment(EnvType.CLIENT)
public final class WaterMeshStats {
    private static final LongAdder SECTIONS = new LongAdder();
    private static final LongAdder BUILD_NANOS = new LongAdder();
    private static final LongAdder FLUID_NANOS = new LongAdder();
    private static final ThreadLocal<long[]> STARTED = ThreadLocal.withInitial(() -> new long[2]);
    private static final int BUILD = 0, FLUID = 1;
    private static final double NANOS_PER_MICRO = 1000.0;

    private static volatile boolean on;

    private WaterMeshStats() {
    }

    /** Matches the GPU Timings setting. */
    public static void enable(boolean enabled) {
        on = enabled;
    }

    public static void reset() {
        SECTIONS.reset();
        BUILD_NANOS.reset();
        FLUID_NANOS.reset();
    }

    public static void buildStart() {
        if (on) STARTED.get()[BUILD] = System.nanoTime();
    }

    public static void buildEnd() {
        if (!on) return;
        long start = STARTED.get()[BUILD];
        if (start == 0) return;
        BUILD_NANOS.add(System.nanoTime() - start);
        SECTIONS.increment();
        STARTED.get()[BUILD] = 0;
    }

    public static void fluidStart() {
        if (on) STARTED.get()[FLUID] = System.nanoTime();
    }

    public static void fluidEnd() {
        if (!on) return;
        long start = STARTED.get()[FLUID];
        if (start == 0) return;
        FLUID_NANOS.add(System.nanoTime() - start);
        STARTED.get()[FLUID] = 0;
    }

    /** Debug-screen line, or null before any section was built with timing on. */
    public static String line() {
        long sections = SECTIONS.sum();
        if (sections == 0) return null;
        return String.format("ME water meshing (%s): %.1f us a section build, %.1f us of it fluids, over %d sections",
                WaterLook.meshing() ? "on" : "off", BUILD_NANOS.sum() / NANOS_PER_MICRO / sections,
                FLUID_NANOS.sum() / NANOS_PER_MICRO / sections, sections);
    }
}

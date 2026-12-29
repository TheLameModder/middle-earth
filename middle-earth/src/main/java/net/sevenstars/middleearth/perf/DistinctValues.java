package net.sevenstars.middleearth.perf;

import java.util.function.Consumer;

/** Implemented on paletted containers: each distinct value once, in first-seen order, without allocating. */
public interface DistinctValues {
    void middleearth$forEachDistinct(Consumer<Object> action);
}

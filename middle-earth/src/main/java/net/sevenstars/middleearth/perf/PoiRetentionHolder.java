package net.sevenstars.middleearth.perf;

/** Implemented on the chunk manager: its world's points-of-interest retention, for the stats and tests. */
public interface PoiRetentionHolder {
    PoiRetention middleearth$poiRetention();

    /** Points-of-interest sections this world holds in memory. */
    int middleearth$poiSections();
}

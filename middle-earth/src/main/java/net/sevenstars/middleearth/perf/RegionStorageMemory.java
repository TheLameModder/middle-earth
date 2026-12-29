package net.sevenstars.middleearth.perf;

/** Implemented on vanilla's section storage (points of interest): letting go of a chunk's sections that are already on disk. */
public interface RegionStorageMemory {
    /** What happened to a chunk asked to be forgotten. */
    enum Forget {
        /** its sections left memory; the next lookup reads them back from disk */
        FORGOTTEN,
        /** nothing of it was in memory */
        NOT_LOADED,
        /** it has changes not saved yet: try again later */
        UNSAVED,
        /** a load of it is still running: try again later */
        LOADING,
        /** it holds points of interest, which stay in memory as in vanilla */
        IN_USE
    }

    Forget middleearth$forget(long chunk);

    /** Section entries held in memory, for the stats. */
    int middleearth$loadedSections();
}

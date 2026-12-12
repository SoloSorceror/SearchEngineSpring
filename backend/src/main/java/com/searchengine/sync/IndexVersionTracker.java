package com.searchengine.sync;

/**
 * Tracks the monotonic index epoch used for versioned L1/L2 cache keys and cluster telemetry.
 */
public interface IndexVersionTracker {

    /**
     * Returns the node's current local index epoch without blocking on network I/O.
     */
    long currentVersion();

    /**
     * Atomically advances the index epoch after a document ingestion mutation.
     */
    long incrementVersion();

    /**
     * Monotonically advances the local epoch to at least {@code targetVersion}.
     */
    void syncTo(long targetVersion);

    /**
     * Synchronizes the local epoch from the shared remote coordinator during startup rebuilds.
     */
    default void syncFromSource() {
        // No-op for local-only trackers
    }

    /**
     * Resets the local epoch counter (primarily used by tests clearing in-memory state).
     */
    default void reset() {
        // No-op unless supported
    }
}

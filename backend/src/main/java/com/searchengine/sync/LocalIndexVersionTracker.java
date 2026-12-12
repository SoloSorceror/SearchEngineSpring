package com.searchengine.sync;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Thread-safe, in-memory {@link IndexVersionTracker} backed by an {@link AtomicLong}.
 */
public class LocalIndexVersionTracker implements IndexVersionTracker {

    private final AtomicLong version = new AtomicLong(0L);

    @Override
    public long currentVersion() {
        return version.get();
    }

    @Override
    public long incrementVersion() {
        return version.incrementAndGet();
    }

    @Override
    public void syncTo(long targetVersion) {
        if (targetVersion > 0L) {
            version.accumulateAndGet(targetVersion, Math::max);
        }
    }

    @Override
    public void reset() {
        version.set(0L);
    }
}

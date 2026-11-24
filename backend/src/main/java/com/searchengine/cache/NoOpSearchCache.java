package com.searchengine.cache;

import java.time.Duration;
import java.util.Optional;

/**
 * Pure-Java Null Object implementation of {@link SearchCache} used when L2 caching is disabled.
 */
public class NoOpSearchCache<K, V> implements SearchCache<K, V> {

    @Override
    public Optional<V> get(K key) {
        return Optional.empty();
    }

    @Override
    public void put(K key, V value) {
        // Intentional no-op
    }

    @Override
    public void put(K key, V value, Duration ttl) {
        // Intentional no-op
    }

    @Override
    public void invalidate(K key) {
        // Intentional no-op
    }

    @Override
    public void clear() {
        // Intentional no-op
    }

    @Override
    public int size() {
        return 0;
    }
}

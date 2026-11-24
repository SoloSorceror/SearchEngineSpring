package com.searchengine.cache;

import java.time.Duration;
import java.util.Optional;

/**
 * Pure-Java contract for a bounded, TTL-aware cache tier.
 */
public interface SearchCache<K, V> {

    /**
     * Retrieves a non-expired value for {@code key}, refreshing recency if applicable.
     */
    Optional<V> get(K key);

    /**
     * Stores {@code value} under {@code key} using the cache's default TTL.
     */
    void put(K key, V value);

    /**
     * Stores {@code value} under {@code key} with an explicit {@code ttl}.
     */
    void put(K key, V value, Duration ttl);

    /**
     * Removes a single key from the cache if present.
     */
    void invalidate(K key);

    /**
     * Removes all entries from the cache.
     */
    void clear();

    /**
     * Returns the current number of entries held in the cache.
     */
    int size();
}

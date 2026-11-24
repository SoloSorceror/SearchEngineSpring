package com.searchengine.cache;

import java.util.Objects;
import java.util.Optional;

/**
 * Pure-Java coordinator across an L1 local cache and an L2 global cache.
 * Promotes L2 hits into L1 automatically to accelerate subsequent requests on the same node.
 */
public class TwoTierCacheManager<K, V> {

    private final SearchCache<K, V> l1Cache;
    private final SearchCache<K, V> l2Cache;

    public TwoTierCacheManager(SearchCache<K, V> l1Cache, SearchCache<K, V> l2Cache) {
        this.l1Cache = Objects.requireNonNull(l1Cache, "l1Cache must not be null");
        this.l2Cache = Objects.requireNonNull(l2Cache, "l2Cache must not be null");
    }

    public CacheLookupResult<V> get(K key) {
        if (key == null) {
            return CacheLookupResult.miss();
        }
        Optional<V> l1Hit = l1Cache.get(key);
        if (l1Hit.isPresent()) {
            return CacheLookupResult.l1Hit(l1Hit.get());
        }

        Optional<V> l2Hit = l2Cache.get(key);
        if (l2Hit.isPresent()) {
            V value = l2Hit.get();
            l1Cache.put(key, value);
            return CacheLookupResult.l2Hit(value);
        }

        return CacheLookupResult.miss();
    }

    public void put(K key, V value) {
        Objects.requireNonNull(key, "cache key must not be null");
        Objects.requireNonNull(value, "cache value must not be null");
        l2Cache.put(key, value);
        l1Cache.put(key, value);
    }

    /**
     * Clears only the local L1 cache on this node without disturbing shared L2 entries.
     */
    public void invalidateLocal() {
        l1Cache.clear();
    }

    public void clearAll() {
        l1Cache.clear();
        l2Cache.clear();
    }
}

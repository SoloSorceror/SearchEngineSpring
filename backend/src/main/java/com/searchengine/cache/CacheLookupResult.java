package com.searchengine.cache;

import java.util.Optional;

/**
 * Outcome of querying a {@link TwoTierCacheManager}, including the cache tier that matched.
 */
public record CacheLookupResult<V>(
        Optional<V> value,
        CacheStatus status
) {

    public static <V> CacheLookupResult<V> l1Hit(V value) {
        return new CacheLookupResult<>(Optional.of(value), CacheStatus.L1_HIT);
    }

    public static <V> CacheLookupResult<V> l2Hit(V value) {
        return new CacheLookupResult<>(Optional.of(value), CacheStatus.L2_HIT);
    }

    public static <V> CacheLookupResult<V> miss() {
        return new CacheLookupResult<>(Optional.empty(), CacheStatus.MISS);
    }
}

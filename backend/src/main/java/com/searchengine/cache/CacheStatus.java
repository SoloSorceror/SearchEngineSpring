package com.searchengine.cache;

/**
 * Outcome of looking up a query or prefix across cache tiers.
 */
public enum CacheStatus {
    L1_HIT,
    L2_HIT,
    MISS,
    NONE
}

package com.searchengine.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties controlling L1 local and L2 Redis cache behavior.
 *
 * @param l1MaxSize    maximum cached entries per local L1 cache instance
 * @param l1TtlSeconds time-to-live in seconds for local L1 entries
 * @param l2Enabled    whether Redis L2 global caching is enabled
 * @param l2TtlSeconds time-to-live in seconds for shared Redis L2 entries
 */
@ConfigurationProperties(prefix = "app.cache")
public record CacheProperties(
        int l1MaxSize,
        long l1TtlSeconds,
        boolean l2Enabled,
        long l2TtlSeconds
) {

    public CacheProperties {
        if (l1MaxSize <= 0) {
            l1MaxSize = 256;
        }
        if (l1TtlSeconds <= 0) {
            l1TtlSeconds = 60L;
        }
        if (l2TtlSeconds <= 0) {
            l2TtlSeconds = 300L;
        }
    }
}

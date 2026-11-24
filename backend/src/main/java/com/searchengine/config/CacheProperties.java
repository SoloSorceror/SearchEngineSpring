package com.searchengine.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties controlling L1 local cache capacity and expiration.
 *
 * @param l1MaxSize    maximum cached entries per local cache instance
 * @param l1TtlSeconds time-to-live in seconds for cached entries
 */
@ConfigurationProperties(prefix = "app.cache")
public record CacheProperties(int l1MaxSize, long l1TtlSeconds) {

    public CacheProperties {
        if (l1MaxSize <= 0) {
            l1MaxSize = 256;
        }
        if (l1TtlSeconds <= 0) {
            l1TtlSeconds = 60L;
        }
    }
}

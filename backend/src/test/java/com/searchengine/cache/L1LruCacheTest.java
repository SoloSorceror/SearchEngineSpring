package com.searchengine.cache;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class L1LruCacheTest {

    @Test
    void evictsLeastRecentlyUsedEntryAndPromotesAccessedKeysToMru() {
        AtomicLong clock = new AtomicLong(1_000L);
        L1LruCache<String, String> cache = new L1LruCache<>(2, Duration.ofSeconds(60), clock::get);

        cache.put("k1", "v1");
        cache.put("k2", "v2");

        // Accessing k1 moves it to MRU so k2 becomes the LRU entry
        assertThat(cache.get("k1")).contains("v1");

        cache.put("k3", "v3");

        assertThat(cache.size()).isEqualTo(2);
        assertThat(cache.get("k2")).isEmpty();
        assertThat(cache.get("k1")).contains("v1");
        assertThat(cache.get("k3")).contains("v3");
    }

    @Test
    void expiresEntriesDeterministicallyUsingInjectedClock() {
        AtomicLong clock = new AtomicLong(0L);
        L1LruCache<String, String> cache = new L1LruCache<>(4, Duration.ofSeconds(10), clock::get);

        cache.put("java", "result-1");
        clock.addAndGet(Duration.ofSeconds(9).toNanos());
        assertThat(cache.get("java")).contains("result-1");

        // Advance past 10s TTL
        clock.addAndGet(Duration.ofSeconds(2).toNanos());
        assertThat(cache.get("java")).isEmpty();
        assertThat(cache.size()).isZero();
    }

    @Test
    void overwriteUpdatesValueResetsTtlAndSupportsInvalidateAndClear() {
        AtomicLong clock = new AtomicLong(0L);
        L1LruCache<String, String> cache = new L1LruCache<>(2, Duration.ofSeconds(5), clock::get);

        cache.put("k1", "old");
        clock.addAndGet(Duration.ofSeconds(4).toNanos());
        cache.put("k1", "new"); // resets TTL at t=4s -> expires at t=9s

        clock.addAndGet(Duration.ofSeconds(3).toNanos()); // t=7s
        assertThat(cache.get("k1")).contains("new");

        cache.put("k1", "drop", Duration.ZERO); // non-positive TTL invalidates
        assertThat(cache.get("k1")).isEmpty();

        cache.put("a", "1");
        cache.put("b", "2");
        cache.invalidate("a");
        assertThat(cache.size()).isEqualTo(1);

        cache.clear();
        assertThat(cache.size()).isZero();
        assertThat(cache.get(null)).isEmpty();
    }

    @Test
    void rejectsInvalidCapacityOrTtlAndNormalizesCacheKeys() {
        assertThatThrownBy(() -> new L1LruCache<>(0, Duration.ofSeconds(10)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new L1LruCache<>(5, Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class);

        String k1 = CacheKeyBuilder.searchKey(0L, "Java Concurrency", 10);
        String k2 = CacheKeyBuilder.searchKey(0L, "  java   CONCURRENCY  ", 10);
        assertThat(k1).isEqualTo(k2).isEqualTo("search:v0:java concurrency:10");

        String a1 = CacheKeyBuilder.autocompleteKey(2L, "  Spring  Boot ", 5);
        assertThat(a1).isEqualTo("auto:v2:spring boot:5");
    }
}

package com.searchengine.cache;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TwoTierCacheManagerTest {

    private L1LruCache<String, String> l1;
    private L1LruCache<String, String> l2;
    private TwoTierCacheManager<String, String> manager;

    @BeforeEach
    void setUp() {
        AtomicLong clock = new AtomicLong(0L);
        l1 = new L1LruCache<>(10, Duration.ofSeconds(60), clock::get);
        l2 = new L1LruCache<>(10, Duration.ofSeconds(300), clock::get);
        manager = new TwoTierCacheManager<>(l1, l2);
    }

    @Test
    void promotesL2HitIntoL1ForSubsequentRequests() {
        l2.put("search:v0:java:10", "cached-from-redis");

        // Engine-2 starts with cold L1 -> hits L2 and promotes to L1
        CacheLookupResult<String> firstLookup = manager.get("search:v0:java:10");
        assertThat(firstLookup.status()).isEqualTo(CacheStatus.L2_HIT);
        assertThat(firstLookup.value()).contains("cached-from-redis");
        assertThat(l1.get("search:v0:java:10")).contains("cached-from-redis");

        // Second lookup is now served straight from L1
        CacheLookupResult<String> secondLookup = manager.get("search:v0:java:10");
        assertThat(secondLookup.status()).isEqualTo(CacheStatus.L1_HIT);
        assertThat(secondLookup.value()).contains("cached-from-redis");
    }

    @Test
    void writeThroughPopulatesBothTiersAndInvalidateLocalPreservesL2() {
        assertThat(manager.get("missing").status()).isEqualTo(CacheStatus.MISS);

        manager.put("k1", "value-1");
        assertThat(l1.get("k1")).contains("value-1");
        assertThat(l2.get("k1")).contains("value-1");

        manager.invalidateLocal();
        assertThat(l1.size()).isZero();
        assertThat(l2.get("k1")).contains("value-1");
    }
}

package com.searchengine.sync;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

@ExtendWith(MockitoExtension.class)
class RedisIndexVersionTrackerTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOps;

    private RedisIndexVersionTracker tracker;

    @BeforeEach
    void setUp() {
        tracker = new RedisIndexVersionTracker(redisTemplate);
    }

    @Test
    void incrementVersionUsesRedisIncrAndAdvancesMonotonically() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.increment(RedisIndexVersionTracker.REDIS_VERSION_KEY)).thenReturn(1L, 2L);

        assertThat(tracker.currentVersion()).isZero();
        assertThat(tracker.incrementVersion()).isEqualTo(1L);
        assertThat(tracker.incrementVersion()).isEqualTo(2L);
        assertThat(tracker.currentVersion()).isEqualTo(2L);

        // Older out-of-order epoch must never regress the local version
        tracker.syncTo(1L);
        assertThat(tracker.currentVersion()).isEqualTo(2L);

        tracker.syncTo(5L);
        assertThat(tracker.currentVersion()).isEqualTo(5L);
    }

    @Test
    void syncFromSourceAlignsWithExistingClusterEpochOnStartup() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(RedisIndexVersionTracker.REDIS_VERSION_KEY)).thenReturn("14");

        tracker.syncFromSource();

        assertThat(tracker.currentVersion()).isEqualTo(14L);
    }

    @Test
    void failsOpenToLocalCounterWhenRedisIsUnavailable() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.increment(RedisIndexVersionTracker.REDIS_VERSION_KEY))
                .thenThrow(new RedisConnectionFailureException("Redis unavailable"));
        when(valueOps.get(RedisIndexVersionTracker.REDIS_VERSION_KEY))
                .thenThrow(new RedisConnectionFailureException("Redis unavailable"));

        assertThat(tracker.incrementVersion()).isEqualTo(1L);
        tracker.syncFromSource();
        assertThat(tracker.currentVersion()).isEqualTo(1L);
    }
}

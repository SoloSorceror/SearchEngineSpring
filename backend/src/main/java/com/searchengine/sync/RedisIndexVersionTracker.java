package com.searchengine.sync;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Fail-open Redis-coordinated {@link IndexVersionTracker} using atomic {@code INCR} epochs
 * for O(1) L2 cache invalidation across search replicas without blocking {@code FLUSHDB}.
 */
public class RedisIndexVersionTracker implements IndexVersionTracker {

    public static final String REDIS_VERSION_KEY = "search:index:version";

    private static final Logger log = LoggerFactory.getLogger(RedisIndexVersionTracker.class);

    private final StringRedisTemplate redisTemplate;
    private final AtomicLong localVersion = new AtomicLong(0L);

    public RedisIndexVersionTracker(StringRedisTemplate redisTemplate) {
        this.redisTemplate = Objects.requireNonNull(redisTemplate, "redisTemplate must not be null");
    }

    @Override
    public long currentVersion() {
        return localVersion.get();
    }

    @Override
    public long incrementVersion() {
        try {
            Long next = redisTemplate.opsForValue().increment(REDIS_VERSION_KEY);
            if (next != null) {
                return localVersion.accumulateAndGet(next, Math::max);
            }
        } catch (Exception ex) {
            log.warn("Redis version INCR failed; falling back to local epoch increment: {}", ex.getMessage());
        }
        return localVersion.incrementAndGet();
    }

    @Override
    public void syncTo(long targetVersion) {
        if (targetVersion > 0L) {
            localVersion.accumulateAndGet(targetVersion, Math::max);
        }
    }

    @Override
    public void syncFromSource() {
        try {
            String raw = redisTemplate.opsForValue().get(REDIS_VERSION_KEY);
            if (raw != null && !raw.isBlank()) {
                long remoteVersion = Long.parseLong(raw.trim());
                syncTo(remoteVersion);
                log.info("Synchronized local index epoch with Redis cluster version v{}", localVersion.get());
            }
        } catch (Exception ex) {
            log.warn("Could not read cluster index version from Redis on startup; keeping local v{}: {}",
                    localVersion.get(), ex.getMessage());
        }
    }

    @Override
    public void reset() {
        localVersion.set(0L);
    }
}

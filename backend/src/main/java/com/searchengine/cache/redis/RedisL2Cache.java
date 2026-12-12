package com.searchengine.cache.redis;

import com.searchengine.cache.SearchCache;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Fail-open Redis-backed L2 global cache serializing values as JSON via Jackson 3.
 */
public class RedisL2Cache<V> implements SearchCache<String, V> {

    private static final Logger log = LoggerFactory.getLogger(RedisL2Cache.class);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final TypeReference<V> valueType;
    private final Duration defaultTtl;

    public RedisL2Cache(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            TypeReference<V> valueType,
            Duration defaultTtl
    ) {
        this.redisTemplate = Objects.requireNonNull(redisTemplate, "redisTemplate must not be null");
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
        this.valueType = Objects.requireNonNull(valueType, "valueType must not be null");
        Objects.requireNonNull(defaultTtl, "defaultTtl must not be null");
        if (defaultTtl.isZero() || defaultTtl.isNegative()) {
            throw new IllegalArgumentException("defaultTtl must be positive");
        }
        this.defaultTtl = defaultTtl;
    }

    @Override
    public Optional<V> get(String key) {
        if (key == null || key.isBlank()) {
            return Optional.empty();
        }
        try {
            String json = redisTemplate.opsForValue().get(key);
            if (json == null || json.isBlank()) {
                return Optional.empty();
            }
            return Optional.ofNullable(objectMapper.readValue(json, valueType));
        } catch (Exception ex) {
            log.warn("Redis L2 cache read failed for key '{}'; failing open to index lookup: {}", key, ex.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public void put(String key, V value) {
        put(key, value, defaultTtl);
    }

    @Override
    public void put(String key, V value, Duration ttl) {
        Objects.requireNonNull(key, "cache key must not be null");
        Objects.requireNonNull(value, "cache value must not be null");
        Objects.requireNonNull(ttl, "ttl must not be null");

        if (ttl.isZero() || ttl.isNegative()) {
            invalidate(key);
            return;
        }
        try {
            String json = objectMapper.writeValueAsString(value);
            redisTemplate.opsForValue().set(key, json, ttl);
        } catch (Exception ex) {
            log.warn("Redis L2 cache write failed for key '{}'; continuing without L2 write: {}", key, ex.getMessage());
        }
    }

    @Override
    public void invalidate(String key) {
        if (key == null || key.isBlank()) {
            return;
        }
        try {
            redisTemplate.delete(key);
        } catch (Exception ex) {
            log.warn("Redis L2 cache invalidate failed for key '{}': {}", key, ex.getMessage());
        }
    }

    @Override
    public void clear() {
        // Intentional non-blocking no-op: avoid KEYS * / FLUSHDB on shared Redis.
        // Versioned cache key epochs (search:v{N}:...) handle O(1) global invalidation without blocking.
        log.debug("Skipping global Redis clear() to avoid blocking shared L2 cache");
    }

    @Override
    public int size() {
        return -1;
    }
}

package com.searchengine.cache;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.LongSupplier;

/**
 * Thread-safe, bounded O(1) LRU cache with lazy TTL expiration built from scratch
 * using a {@link HashMap}, sentinel Doubly Linked List, and {@link ReentrantLock}.
 *
 * <p>Note: Because even {@link #get(Object)} mutates doubly-linked-list node order,
 * classic LRU requires exclusive locking on reads as well as writes.
 */
public class L1LruCache<K, V> implements SearchCache<K, V> {

    private final int maxCapacity;
    private final Duration defaultTtl;
    private final LongSupplier nanoTimeSource;
    private final ReentrantLock lock = new ReentrantLock();

    // Guarded by lock
    private final Map<K, CacheNode<K, V>> map;
    private final CacheNode<K, V> head;
    private final CacheNode<K, V> tail;

    public L1LruCache(int maxCapacity, Duration defaultTtl) {
        this(maxCapacity, defaultTtl, System::nanoTime);
    }

    public L1LruCache(int maxCapacity, Duration defaultTtl, LongSupplier nanoTimeSource) {
        if (maxCapacity <= 0) {
            throw new IllegalArgumentException("maxCapacity must be greater than 0");
        }
        Objects.requireNonNull(defaultTtl, "defaultTtl must not be null");
        if (defaultTtl.isZero() || defaultTtl.isNegative()) {
            throw new IllegalArgumentException("defaultTtl must be positive");
        }
        this.maxCapacity = maxCapacity;
        this.defaultTtl = defaultTtl;
        this.nanoTimeSource = Objects.requireNonNull(nanoTimeSource, "nanoTimeSource must not be null");
        this.map = new HashMap<>(maxCapacity);
        this.head = new CacheNode<>(null, null, 0L);
        this.tail = new CacheNode<>(null, null, 0L);
        this.head.next = this.tail;
        this.tail.prev = this.head;
    }

    @Override
    public Optional<V> get(K key) {
        if (key == null) {
            return Optional.empty();
        }
        lock.lock();
        try {
            CacheNode<K, V> node = map.get(key);
            if (node == null) {
                return Optional.empty();
            }
            if (isExpired(node, nanoTimeSource.getAsLong())) {
                unlink(node);
                map.remove(key);
                return Optional.empty();
            }
            moveToFront(node);
            return Optional.of(node.value);
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void put(K key, V value) {
        put(key, value, defaultTtl);
    }

    @Override
    public void put(K key, V value, Duration ttl) {
        Objects.requireNonNull(key, "cache key must not be null");
        Objects.requireNonNull(value, "cache value must not be null");
        Objects.requireNonNull(ttl, "ttl must not be null");

        if (ttl.isZero() || ttl.isNegative()) {
            invalidate(key);
            return;
        }

        long expiresAtNanos = nanoTimeSource.getAsLong() + ttl.toNanos();
        lock.lock();
        try {
            CacheNode<K, V> existing = map.get(key);
            if (existing != null) {
                existing.value = value;
                existing.expiresAtNanos = expiresAtNanos;
                moveToFront(existing);
                return;
            }

            CacheNode<K, V> node = new CacheNode<>(key, value, expiresAtNanos);
            map.put(key, node);
            addToFront(node);

            if (map.size() > maxCapacity) {
                evictLeastRecentlyUsed();
            }
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void invalidate(K key) {
        if (key == null) {
            return;
        }
        lock.lock();
        try {
            CacheNode<K, V> removed = map.remove(key);
            if (removed != null) {
                unlink(removed);
            }
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void clear() {
        lock.lock();
        try {
            map.clear();
            head.next = tail;
            tail.prev = head;
        } finally {
            lock.unlock();
        }
    }

    @Override
    public int size() {
        lock.lock();
        try {
            return map.size();
        } finally {
            lock.unlock();
        }
    }

    private boolean isExpired(CacheNode<K, V> node, long nowNanos) {
        return (nowNanos - node.expiresAtNanos) >= 0L;
    }

    private void addToFront(CacheNode<K, V> node) {
        node.prev = head;
        node.next = head.next;
        head.next.prev = node;
        head.next = node;
    }

    private void unlink(CacheNode<K, V> node) {
        node.prev.next = node.next;
        node.next.prev = node.prev;
        node.prev = null;
        node.next = null;
    }

    private void moveToFront(CacheNode<K, V> node) {
        unlink(node);
        addToFront(node);
    }

    private void evictLeastRecentlyUsed() {
        CacheNode<K, V> lru = tail.prev;
        if (lru != head) {
            unlink(lru);
            map.remove(lru.key);
        }
    }

    private static final class CacheNode<K, V> {
        private final K key;
        private V value;
        private long expiresAtNanos;
        private CacheNode<K, V> prev;
        private CacheNode<K, V> next;

        private CacheNode(K key, V value, long expiresAtNanos) {
            this.key = key;
            this.value = value;
            this.expiresAtNanos = expiresAtNanos;
        }
    }
}

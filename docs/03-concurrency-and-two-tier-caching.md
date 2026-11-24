# 03 — Concurrency, Thread Safety & Two-Tier Caching

---

## 1. Why Thread Safety Is Mandatory in Spring Boot

Embedded Tomcat processes incoming HTTP requests using a pool of worker threads (up to ~200 concurrent threads by default). Without explicit synchronization:
- **Thread A** running `/api/search` iterates over `postings` or `docLengths` while **Thread B** (`LocalIndexEventBus` / `StartupIndexLoader`) mutates `HashMap`s and `TrieNode`s -> throws `ConcurrentModificationException` or corrupts internal map/tree links.
- **Torn Reads in BM25:** Even if every individual method had a lock, reading `N = 10` from `getDocumentCount()` and then reading `avgdl` after a concurrent writer inserted Doc #11 would compute mathematically inconsistent BM25 scores!

---

## 2. Read/Write Locking Strategy

### A. Snapshot-Consistent `ReentrantReadWriteLock` (`InMemoryInvertedIndex`)
- Allows **multiple reader threads** to search simultaneously (`readLock`), while giving a writer **exclusive access** (`writeLock`).
- **`withReadLock(Function<SearchIndexReader, T> action)`:** `DefaultSearchService` acquires a **single `readLock`** for the entire search execution (`findCandidateDocIds` -> `Bm25Scorer.score` across all candidates -> `getDocument` + `SnippetGenerator`). Every document is scored against the exact same corpus snapshot (`N`, `avgdl`, `df`, `tf`).
- **`indexAll` Batch Write Lock:** On startup rebuild, `InMemoryInvertedIndex.indexAll` acquires `writeLock` **once** for the entire document batch rather than locking/unlocking per document.
- Every `lock()` is strictly paired with `try { ... } finally { lock.unlock(); }`.

### B. Lock Decoupling (`TrieAutocompleteEngine`)
`TrieAutocompleteEngine` owns its own **independent** `ReentrantReadWriteLock`.
- **Benefit:** Updating the Trie never blocks BM25 search queries, and BM25 reads never block Trie reads/writes.
- **Deadlock Freedom:** Neither engine ever acquires the other's lock while holding its own (zero lock nesting!).

---

## 3. Custom Thread-Safe `L1LruCache<K, V>` (`com.searchengine.cache`)

Instead of relying blindly on a black-box library, we built our L1 cache from scratch with **$O(1)$ average get, put, and eviction** plus lazy TTL expiration.

### Internal Data Structure
```text
Map<K, CacheNode<K, V>> map  ──points to──▶  Doubly Linked List with Sentinels:

  [HEAD sentinel] ◀──▶ [MRU Node] ◀──▶ [Middle Node] ◀──▶ [LRU Node] ◀──▶ [TAIL sentinel]
                            ▲                                   ▲
                    Moved here on                       Evicted first when
                     get() or put()                     map.size() > maxCapacity
```

Using dummy `head` and `tail` sentinel nodes eliminates null-head / null-tail edge-case branches in `addToFront`, `unlink`, and `evictLeastRecentlyUsed`!

### Key Concurrency & Correctness Details
1. **Why `ReentrantLock` instead of `ReadWriteLock` on LRU?**
   In a classic LRU cache, **even a `get(key)` mutates state** (`moveToFront(node)` rewires doubly-linked-list pointers!). Therefore, `get()` cannot run concurrently with another `get()`. In ultra-high-QPS production systems, **Caffeine** solves this contention using lock-free ring buffers and the **W-TinyLFU** eviction policy — and because `L1LruCache` sits behind our `SearchCache<K, V>` interface, swapping in Caffeine is a 1-bean change.
2. **Wrap-Safe Lazy TTL Check:**
   `isExpired` uses `(nowNanos - node.expiresAtNanos) >= 0L` instead of `nowNanos >= node.expiresAtNanos`, which remains accurate even if `System.nanoTime()` wraps around `Long.MAX_VALUE`.
3. **Deterministic Unit Testing via `LongSupplier nanoTimeSource`:**
   Injecting a fake `AtomicLong` clock (`clock::get`) lets `L1LruCacheTest` simulate 10-second TTL expiration instantly and deterministically with zero `Thread.sleep()`.

---

## 4. Two-Tier Cache Architecture (`TwoTierCacheManager` + `RedisL2Cache`)

```mermaid
flowchart TD
    Req["Query: CacheKeyBuilder.searchKey(v0, query, limit)"] --> L1{"Check L1LruCache"}
    L1 -->|"Hit & not expired"| RetL1["Return L1_HIT (~0.1 ms)"]
    L1 -->|"Miss"| L2{"Check RedisL2Cache"}
    L2 -->|"Hit (JSON deserialized)"| Promote["Promote into L1LruCache"] --> RetL2["Return L2_HIT (~1-3 ms)"]
    L2 -->|"Miss or Redis error (Fail-Open)"| Compute["Compute via Index / Trie"] --> Write["Write L2 (TTL 300s) + L1 (TTL 60s)"] --> RetMiss["Return MISS"]
```

### Production Guardrails Built Into `RedisL2Cache`
1. **Fail-Open Resilience:** All `StringRedisTemplate` and Jackson 3 calls are wrapped in `try/catch (Exception ex)`. If Redis is down or restarts, `RedisL2Cache` logs a warning and returns `Optional.empty()`, so search requests continue succeeding via L1 + In-Memory Index instead of returning HTTP `500`.
2. **Explicit Jackson 3 `TypeReference`:** Uses `tools.jackson.databind.ObjectMapper` with explicit `TypeReference<CachedSearchResult>` and `TypeReference<List<String>>` so deserialized objects always preserve exact Java `record` / `List` types (not generic `LinkedHashMap`s).
3. **No Blocking Redis Commands:** `RedisL2Cache.clear()` intentionally avoids `KEYS *` or `FLUSHDB` (which block Redis's single-threaded event loop across all clients). In `v1.0`, Redis entries expire cleanly via their 300s TTL; in `v2.0`, incrementing `indexVersion` in `CacheKeyBuilder` (`search:v{n}:...`) provides instant $O(1)$ global invalidation.

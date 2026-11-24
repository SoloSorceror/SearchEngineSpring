# 07 — Automated Testing Suite & Big Tech Interview Q&A

---

## 1. Automated Test Inventory (49 Tests Across 13 Suites)

| Test Suite | Scope & Tooling | What It Verifies |
| :--- | :--- | :--- |
| `StandardTextAnalyzerTest` (3) | Pure JUnit 5 | Punctuation stripping, lowercasing, stop-word filtering, guarded stemming (`running -> run`, `redis -> redis`, `spring -> spring`). |
| `InMemoryInvertedIndexTest` (4) | Pure JUnit 5 | Separate `TITLE`/`BODY` postings, $O(1)$ `avgdl`, union candidate lookup, `clear()`, duplicate-ID idempotency, null-ID guard. |
| `Bm25ScorerTest` (4) | Pure JUnit 5 | Title boost (`2.5x`), IDF rare-term advantage, BM25 length normalization, empty corpus safety, deduplicated query terms. |
| `TrieAutocompleteEngineTest` (5) | Pure JUnit 5 | Hybrid weights (`+5` title phrase, `+3` title word, `+1` body word), unstemmed suggestions, Top-K + alphabetical tie-break, multi-word last-token fallback, idempotency. |
| `L1LruCacheTest` (4) | Pure JUnit 5 + Fake Clock | LRU eviction order (`get()` promotes MRU), deterministic TTL expiration via `AtomicLong`, overwrite TTL reset, key normalization. |
| `TwoTierCacheManagerTest` (2) | Pure JUnit 5 | `L1_HIT`, `L2_HIT` + automatic L1 promotion, `MISS` write-through, `invalidateLocal()` preserving L2. |
| `RedisL2CacheTest` (2) | JUnit 5 + Mockito + Jackson 3 | JSON round-trip (`CachedSearchResult` & `List<String>`), TTL writes, fail-open resilience when Redis throws `RedisConnectionFailureException`. |
| `ConcurrencyStressTest` (1) | 40 Threads + `CountDownLatch` | 32 readers (3,840 operations) + 8 writers (200 docs) simultaneously -> zero exceptions, exact doc count, bounded cache size. |
| `BatchOnlyEventBusTest` (1) | Pure JUnit 5 | Confirms `BatchOnlyEventBus` leaves RAM index & Trie untouched (no split-brain in `v1.0` multi-node mode). |
| `DefaultDocumentServiceTest` (5) | JUnit 5 + Mockito | Trimming inputs, domain mapping, `DocumentNotFoundException`, ordered retrieval, count. |
| `DocumentControllerTest` (7) | `@SpringBootTest` + MockMvc (H2) | `POST /api/docs` (`201`), `400` validation & malformed JSON & invalid path type, `GET /api/docs/{id}` (`200`/`404`), `/api/health`, CORS preflight. |
| `SearchControllerTest` (6) | `@SpringBootTest` + MockMvc (H2) | BM25 ranking & snippets, `limit` vs `totalHits`, `400` param errors, stop-word queries, `StartupIndexLoader` rebuild, `MISS -> L1_HIT -> invalidation`. |
| `AutocompleteControllerTest` (5) | `@SpringBootTest` + MockMvc (H2) | Ranked Trie suggestions, `limit` truncation, `400` validation, `StartupIndexLoader` rebuild, `MISS -> L1_HIT -> invalidation`. |

---

## 2. Top Big Tech Interview Questions & Model Answers

### Q1. Why did you keep `analysis`, `index`, `ranking`, `autocomplete`, and `cache` free of Spring annotations?
> *"I applied Hexagonal Architecture and Dependency Inversion. Keeping core data structures and scoring logic in pure Java lets unit and 40-thread stress tests run in milliseconds without booting Hibernate or Tomcat, and lets us swap Spring, Redis, or Kafka adapters in `config/` without touching core algorithms."*

### Q2. Why use BM25 instead of TF-IDF?
> *"TF-IDF grows linearly with term frequency and ignores document length, letting long repetitive spam docs dominate. BM25 adds term-frequency saturation ($k_1 = 1.5$) so repeating a keyword hits diminishing returns, plus length normalization ($b = 0.75$) comparing each document to `avgdl`. We also indexed `TITLE` and `BODY` in separate `FieldIndex` structures with a `2.5x` title boost."*

### Q3. Why did you put `ReentrantReadWriteLock` on `InMemoryInvertedIndex` AND pass `withReadLock(...)`?
> *"Search traffic is read-heavy (~95% reads), so `ReentrantReadWriteLock` lets reader threads run concurrently. More importantly, computing BM25 requires reading `N`, `avgdl`, `df`, `tf`, and the `DocumentRecord` across multiple calls — `withReadLock` holds a single read lock across the entire query so a concurrent writer can't cause torn corpus statistics mid-query. `TrieAutocompleteEngine` uses an independent `ReentrantReadWriteLock` so there's zero lock nesting or deadlock risk."*

### Q4. Why did your custom `L1LruCache` use `ReentrantLock` instead of `ReadWriteLock`?
> *"In a classic LRU cache, even a `get()` mutates the doubly linked list by moving the accessed node to the MRU head, so reads aren't purely read-only. In high-QPS production workloads, Caffeine avoids this lock contention using lock-free ring buffers and W-TinyLFU eviction — and because our L1 sits behind a `SearchCache` interface, swapping in Caffeine is a one-line bean change."*

### Q5. Why did `engine-1` and `engine-2` need PostgreSQL if the search index is in memory?
> *"Two reasons: first, collision-free auto-increment IDs (`BIGSERIAL`) across multiple containers; second, durability and cold-start recovery — on container restart, `StartupIndexLoader` rebuilds the RAM inverted index and Trie from PostgreSQL, and `HealthController` returns `503 STARTING` until the index is warm so Nginx never routes traffic to an empty engine."*

### Q6. How do you handle document updates across 2 nodes in `v1.0`, and how would you evolve it to real-time (`v2.0`)?
> *"In `v1.0`, `IndexEventBus` runs `BatchOnlyEventBus`: uploads commit to PostgreSQL without mutating one replica's RAM (preventing split-brain), and `rolling-refresh.ps1` restarts `engine-1` then `engine-2` one by one while Nginx `proxy_next_upstream` keeps 100% availability. For `v2.0`, because sync is decoupled behind `IndexEventBus`, we drop in a Redis Pub/Sub or Kafka implementation with per-node consumer groups and bump `indexVersion` in `CacheKeyBuilder` (`search:v15:...`) for instant $O(1)$ cache invalidation without running blocking `KEYS *` or `FLUSHDB` in Redis."*

# 01 — System Architecture & End-to-End Data Flows

## 1. High-Level System Topology (two replicated engine nodes)

```mermaid
flowchart TB
    Browser["User Browser (React SPA)"] -->|"HTTP :80"| Nginx["Nginx Container (search-nginx)<br/>Static UI + Round-Robin LB"]

    Nginx -->|"proxy_pass /api/*"| E1["engine-1 (search-engine-1 :8080)<br/>L1 LRU + Inverted Index + Trie"]
    Nginx -->|"proxy_pass /api/*"| E2["engine-2 (search-engine-2 :8080)<br/>L1 LRU + Inverted Index + Trie"]

    E1 <-->|"L2 Cache (JSON, Fail-Open)"| Redis["Redis 7 (search-redis :6379)"]
    E2 <-->|"L2 Cache (JSON, Fail-Open)"| Redis

    E1 <-->|"Source of Truth + Auto ID"| PG["PostgreSQL 16 (search-postgres :5432)"]
    E2 <-->|"Source of Truth + Auto ID"| PG
```

---

## 2. Clean Architecture & Package Boundaries

The backend enforces a strict **Hexagonal / Clean Layering** rule:

```text
com.searchengine
├── api              # Delivery Layer: HTTP Controllers, Request/Response DTOs, GlobalExceptionHandler
├── service          # Application Layer: Orchestration, transaction boundaries, snippets, cache orchestration
├── domain           # Pure Domain Value Object: DocumentRecord (zero Spring/JPA imports)
├── analysis         # Pure-Java Core: TextTokenizer, TokenFilters, StandardTextAnalyzer
├── index            # Pure-Java Core: SearchIndexReader/Writer, InMemoryInvertedIndex, FieldIndex
├── ranking          # Pure-Java Core: ScoringStrategy, Bm25Scorer
├── autocomplete     # Pure-Java Core: AutocompleteEngine, TrieAutocompleteEngine, TrieNode
├── cache            # Pure-Java Core: SearchCache, L1LruCache, TwoTierCacheManager, CacheKeyBuilder
│   └── redis        # Infrastructure Adapter: RedisL2Cache (Spring Data Redis + Jackson 3)
├── persistence      # Infrastructure Adapter: DocumentEntity, DocumentRepository (Spring Data JPA)
├── sync             # Sync & Lifecycle: IndexEventBus (Local vs BatchOnly), StartupIndexLoader
└── config           # Composition Root: Wires pure-Java beans, CORS, Properties, and Cache/Sync modes
```

### Why Keeping Core Packages Framework-Free Matters
- **Zero Spring or JPA imports** appear in `analysis/`, `index/`, `ranking/`, `autocomplete/`, or top-level `cache/*.java`.
- All core algorithms are instantiated in `SearchEngineConfig` and tested in **milliseconds** as pure JUnit 5 tests without booting Tomcat or Hibernate.

---

## 3. Complete Data Flow Traces

### Flow A: `POST /api/docs` (Uploading a New Document)

```mermaid
sequenceDiagram
    participant UI as UploadDocModal (React)
    participant Nginx as Nginx LB
    participant Ctrl as DocumentController
    participant Ingest as DocumentIngestionService
    participant DocSvc as DefaultDocumentService
    participant DB as PostgreSQL
    participant Bus as IndexEventBus (Local or BatchOnly)

    UI->>Nginx: POST /api/docs {title, information}
    Nginx->>Ctrl: Forward to engine-1 or engine-2
    Ctrl->>Ctrl: @Valid checks CreateDocumentRequest (@NotBlank, @Size)
    Ctrl->>Ingest: ingestDocument(title, information)
    Ingest->>DocSvc: createDocument(title, information) [@Transactional]
    DocSvc->>DocSvc: Trim title & information
    DocSvc->>DB: INSERT INTO documents -> BIGSERIAL generates id
    DB-->>DocSvc: DocumentEntity (id, title, information, createdAt)
    DocSvc-->>Ingest: DocumentRecord (DB transaction COMMITTED!)
    Ingest->>Bus: publishDocumentAdded(savedRecord)
    alt app.sync.provider = local (single node)
        Bus->>Bus: indexWriter.indexDocument(doc)
        Bus->>Bus: autocompleteEngine.indexDocument(doc)
        Bus->>Bus: invalidateLocal() on L1 caches
    else app.sync.provider = batch (Docker v1.0)
        Bus->>Bus: Log persistence only (no RAM mutation -> prevents split-brain)
    end
    Ctrl-->>UI: 201 Created DocumentResponse + ResponseMeta
```

> **Key Engineering Detail:** `@Transactional` lives on `DefaultDocumentService.createDocument`, **not** on `DocumentIngestionService.ingestDocument`. That guarantees the PostgreSQL row is durably committed *before* `IndexEventBus` ever runs!

---

### Flow B: `GET /api/search?q=java+concurrency&limit=10` (Two-Tier Search)

1. **`SearchController.search(q, limit)`:**
   - Captures `startNanos = System.nanoTime()`.
   - Bean validation ensures `q` is `@NotBlank` and `limit` is `[1, 50]`.
   - Trims `q` and calls `DefaultSearchService.search(trimmedQuery, limit)`.
2. **`DefaultSearchService.search(query, limit)`:**
   - Builds normalized versioned cache key via `CacheKeyBuilder.searchKey(0L, query, limit)` (e.g., `"search:v0:java concurrency:10"`).
   - Calls `searchCacheManager.get(cacheKey)`:
     - **`L1_HIT`:** Found non-expired entry in local `L1LruCache`. Returns immediately (~0.1–0.3 ms).
     - **`L2_HIT`:** Missed L1, found JSON in `RedisL2Cache`, deserialized to `CachedSearchResult`, **promoted into local `L1LruCache`**, and returned (~1–3 ms).
     - **`MISS`:** Missed both L1 and L2. Proceeds to index computation:
       1. `textAnalyzer.analyze(query)` -> `["java", "concurrenc"]` (or stemmed tokens).
       2. Acquires a **single snapshot read lock** via `indexReader.withReadLock(...)`.
       3. `reader.findCandidateDocIds(terms)` collects union of doc IDs from `titleIndex` and `bodyIndex`.
       4. `Bm25Scorer.score(docId, terms, reader)` scores each candidate (`2.5 * BM25_title + 1.0 * BM25_body`).
       5. Filters `score > 0.0`, sorts by `score DESC, docId ASC`.
       6. Computes `totalHits = ranked.size()`, truncates to `limit`, extracts snippets with `SnippetGenerator`, rounds score to 4 decimal places.
       7. Releases `readLock`.
       8. Writes `CachedSearchResult` to `searchCacheManager.put(cacheKey, computed)` (writes L2 Redis + L1 LRU).
3. **`SearchController`** wraps `totalHits`, `results`, and `ResponseMeta` (`servedBy`, `cacheStatus`, `indexVersion`, `latencyMs`) into `200 OK SearchResponse`.

---

### Flow C: `GET /api/autocomplete?prefix=jav&limit=5`

1. `SearchBar.jsx` debounces keystrokes by `200 ms` and attaches an `AbortController` signal.
2. `AutocompleteController.autocomplete(prefix, limit)` validates `@NotBlank prefix` and `limit` in `[1, 20]`.
3. `DefaultAutocompleteService.suggest(trimmedPrefix, limit)`:
   - Key: `CacheKeyBuilder.autocompleteKey(0L, prefix, limit)` -> `"auto:v0:jav:5"`.
   - Checks `autocompleteCacheManager` (`L1_HIT` / `L2_HIT` with L1 promotion / `MISS`).
   - On `MISS`, calls `TrieAutocompleteEngine.suggest(prefix, limit)`:
     - Acquires `rwLock.readLock()`.
     - Normalizes prefix (`"  JAV "` -> `"jav"`), walks Trie to `'v'`, runs bounded DFS + Min-Heap of size `limit`, sorts `frequency DESC, term ASC`.
     - If multi-word prefix has no direct phrase match (e.g., `"spring boot con"`), falls back to autocompleting `"con"` and prepending `"spring boot "`.
   - Writes `List.copyOf(suggestions)` into `autocompleteCacheManager` and returns `AutocompleteResponse`.

---

### Flow D: Startup Lifecycle & `GET /api/health`

1. Spring Boot finishes context initialization -> fires `ApplicationReadyEvent`.
2. `StartupIndexLoader.onApplicationReady()` calls `rebuildIndex()`:
   - Fetches all documents ordered by `id ASC` from PostgreSQL.
   - Clears index, Trie, and local L1 caches.
   - Re-indexes all documents in a single batch `writeLock` per engine (`indexAll`).
   - Sets `volatile boolean ready = true`.
3. `HealthController.health()` checks `startupIndexLoader.isReady()`:
   - Before ready: returns **`503 Service Unavailable`** (`status: "STARTING"`) so Nginx/Docker healthcheck does not route traffic to a cold engine.
   - Once ready: returns **`200 OK`** (`status: "UP"`, `servedBy`, `documentCount`, `indexedDocumentCount`, `indexVersion`).

---

## 4. SOLID Principles & Design Patterns in This Codebase

| Principle / Pattern | Where Applied | Concrete Benefit |
| :--- | :--- | :--- |
| **Single Responsibility (SRP)** | `RegexTokenizer`, `Bm25Scorer`, `SnippetGenerator`, `L1LruCache`, `RedisL2Cache` | Every class has one clear reason to change. |
| **Open/Closed (OCP)** | `TokenFilter` chain, `ScoringStrategy`, `IndexEventBus`, `SearchCache` | Add `KafkaIndexEventBus` or a new `TokenFilter` without editing existing logic. |
| **Liskov Substitution (LSP)** | `L1LruCache`, `RedisL2Cache`, `NoOpSearchCache` implementing `SearchCache` | Any cache implementation drops cleanly into `TwoTierCacheManager`. |
| **Interface Segregation (ISP)** | `SearchIndexReader` vs `SearchIndexWriter` | Controllers & search services can only read; only sync loaders/buses can write. |
| **Dependency Inversion (DIP)** | Services depend on `SearchService`, `ScoringStrategy`, `IndexEventBus`, `SearchCache` | Zero coupling to concrete Redis/JPA/BM25 implementations. |
| **Chain of Responsibility** | `StandardTextAnalyzer` (`Tokenizer` -> ordered `List<TokenFilter>`) | Composable text normalization stages. |
| **Strategy Pattern** | `ScoringStrategy` (`Bm25Scorer`) | Ranking algorithm is swappable at config time. |
| **Null Object Pattern** | `NoOpSearchCache` | Eliminates `if (l2Cache != null)` checks throughout `TwoTierCacheManager`. |

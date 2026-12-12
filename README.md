# Distributed Search Engine

A modular, full-stack distributed search engine built from scratch in **Java 25 + Spring Boot 4**, featuring **field-weighted Okapi BM25 ranking**, **Hybrid Trie autocomplete**, **snapshot-locked in-memory indexing (`ReentrantReadWriteLock`)**, a custom **O(1) L1 LRU cache**, **fail-open Redis L2 caching**, **Redis Pub/Sub live multi-node sync with O(1) versioned cache epochs**, **Nginx load balancing across 2 engine containers**, and a **React 19 + Vite** UI with live node telemetry.

## Key Engineering Highlights

- **From-Scratch Search Core (Framework-Free Java):** Custom text analysis pipeline (`RegexTokenizer` → `LowercaseFilter` → `StopWordFilter` → `SimpleStemmerFilter`), field-weighted inverted index (`TITLE` 2.5× / `BODY` 1.0×), Okapi BM25 scoring (`k1=1.5`, `b=0.75`), and contextual snippet generation.
- **Hybrid Trie Autocomplete:** Indexes natural unstemmed words and weighted full titles (`title phrase: 5`, `title word: 3`, `body word: 1`) with bounded DFS + Min-Heap Top-K extraction and multi-word tail fallback.
- **Lock-Contention-Free Concurrency:** `ReentrantReadWriteLock` protects concurrent index mutations while `withReadLock` exposes an internal lock-free `UnlockedSnapshotReader` view—eliminating per-term re-entrant CAS lock traffic and lifting 32R+4W throughput **23×** (from 928 to 21,420 ops/sec).
- **Two-Tier Caching + O(1) Global Invalidation:** Custom `HashMap` + doubly-linked-list L1 LRU cache with lazy TTL paired with fail-open Redis L2 JSON caching and automatic L2→L1 promotion. Atomic Redis `INCR` index epochs (`search:v{N}:query:limit`) invalidate stale L2 entries in **O(1)** without blocking `FLUSHDB`/`KEYS *`.
- **Live Multi-Node Sync & Failover:** Pluggable `IndexEventBus` supporting `redis` (default in Docker Compose—live Redis Pub/Sub broadcast across replicas with read-your-own-writes), `local` (single-node dev), and `batch` (zero-downtime rolling restart). Nginx round-robins across `engine-1` and `engine-2` with automatic upstream failover.
- **Interactive React UI:** Debounced Trie autocomplete (`AbortController` + keyboard navigation), highlighted BM25 result cards, full document viewer modal (`GET /api/docs/{id}`), live upload modal, and a real-time telemetry bar (`servedBy`, `cacheStatus`, `latencyMs`, `indexVersion`, indexed/DB counts).

---

## Performance Benchmarks

Measured locally on **Java 25** against a reproducible **5,000-document corpus** (10,943 unique Trie terms) using [`scripts/run-benchmark.ps1`](./scripts/run-benchmark.ps1):

| Workload | Metric | Result |
| :--- | :--- | :--- |
| **Corpus Indexing** (5,000 docs: Index + Trie) | Total Time / Throughput | **295 ms** (**~16,958 docs/sec**) |
| **BM25 Full-Text Search (Cache MISS)** | p50 / p95 / p99 / QPS | **1.95 ms** / **2.56 ms** / **3.12 ms** / **500 QPS** |
| **BM25 Full-Text Search (L1 LRU HIT)** | p50 / p99 / QPS | **0.0006 ms** / **0.0010 ms** (**99.97% p99 reduction**) |
| **Hybrid Trie Autocomplete (Cache MISS)** | p50 / p99 / QPS | **0.021 ms** / **0.038 ms** (**66,410 QPS**) |
| **Concurrent Mixed Load (32 Readers + 4 Writers)** | 32,400 ops (zero errors/deadlocks) | **21,420 ops/sec** (1.51 s — **23×** faster after eliminating nested read-lock CAS contention) |

Reproduce anytime:
```powershell
.\scripts\run-benchmark.ps1
```

---

## REST API Overview

| Method & Endpoint | Description |
| :--- | :--- |
| `GET /api/search?q=<query>&limit=10` | Field-weighted BM25 full-text search with snippets, scores, and cache/node telemetry |
| `GET /api/autocomplete?prefix=<text>&limit=5` | Hybrid Trie prefix suggestions with multi-word fallback |
| `POST /api/docs` | Persist document to PostgreSQL, advance index epoch, and sync engine replicas |
| `GET /api/docs` / `GET /api/docs/{id}` | Retrieve all persisted documents or inspect a full document by ID |
| `GET /api/health` | Readiness probe (`200 UP` / `503 STARTING`) exposing instance ID, doc counts, and index epoch |

---

## Run Full Distributed Stack (Nginx + 2 Engines + Redis + PostgreSQL + React UI)

### 1. Build & Launch All 5 Containers
```powershell
docker compose up -d --build
```
- **Web UI & API Gateway (Nginx):** http://localhost
- **Health Endpoint:** http://localhost/api/health
- **Default Sync Mode:** `SYNC_PROVIDER=redis` (live Pub/Sub sync + atomic Redis `indexVersion` epochs across `engine-1` and `engine-2`)

### 2. Seed Sample Technical Documents
```powershell
.\scripts\seed-docs.ps1
```

### 3. Optional Batch Mode & Zero-Downtime Rolling Refresh
To test immutable batch replicas without live Pub/Sub (`SYNC_PROVIDER=batch`), run the rolling refresh script to rebuild both engines' in-memory indexes with zero downtime:
```powershell
.\scripts\rolling-refresh.ps1
```

---

## Local Development Mode (Single Node)

### 1. Start PostgreSQL
```powershell
docker compose up -d postgres
```

### 2. Run Backend Tests (54 Automated Tests) & Server
```powershell
cd backend
mvn test
mvn spring-boot:run
```
- **Health Check:** http://localhost:8080/api/health
- **Swagger UI:** http://localhost:8080/swagger-ui/index.html

### 3. Run React Frontend (Vite Dev Server)
```powershell
cd frontend
npm install
npm run dev
```
- **Frontend UI:** http://localhost:5173 (proxies `/api/*` automatically to `http://localhost:8080`)

---

## Deep-Dive Documentation

See **[docs/README.md](./docs/README.md)** for full technical walkthroughs:
- End-to-end architecture & data flow traces
- BM25, Text Analysis, and Hybrid Trie algorithms from scratch
- Multithreading (`ReentrantReadWriteLock`), custom `L1LruCache`, and Redis L2 caching
- Exhaustive class-by-class & method-by-method backend + React reference
- Line-by-line explanations of `Dockerfile`, `nginx.conf`, `docker-compose.yml`, and scripts

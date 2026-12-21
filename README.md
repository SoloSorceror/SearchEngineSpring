# Full-Text Search Engine (Java + Spring Boot)

[![CI](https://github.com/SoloSorceror/SearchEngineSpring/actions/workflows/ci.yml/badge.svg)](https://github.com/SoloSorceror/SearchEngineSpring/actions/workflows/ci.yml)

A full-text search engine written from scratch in **Java 25 + Spring Boot 4**. It has its own text analysis pipeline, a field-weighted inverted index with **Okapi BM25** ranking, **Trie-based autocomplete**, a custom **L1 LRU cache** backed by an optional **Redis L2 cache**, and a **React + Vite** UI.

For deployment it runs as **two replicated engine nodes behind Nginx**. Each node holds the full index in memory, and writes are propagated to the other node through **Redis Pub/Sub** with a versioned cache epoch. This is replication, not sharding: every node can answer every query on its own.

> **Project history:** I developed this project in a local Git repository (Nov–Dec 2026) and pushed it to GitHub when I created this repo on Dec 12, 2026. That is why the early commits are close together. Later changes are committed here as I make them; see [CHANGELOG.md](./CHANGELOG.md).

## Key Engineering Highlights

- **From-Scratch Search Core (Framework-Free Java):** Custom text analysis pipeline (`RegexTokenizer` → `LowercaseFilter` → `StopWordFilter` → `SimpleStemmerFilter`), field-weighted inverted index (`TITLE` 2.5× / `BODY` 1.0×), Okapi BM25 scoring (`k1=1.5`, `b=0.75`), and contextual snippet generation.
- **Hybrid Trie Autocomplete:** Indexes natural unstemmed words and weighted full titles (`title phrase: 5`, `title word: 3`, `body word: 1`) with bounded DFS + Min-Heap Top-K extraction and multi-word tail fallback.
- **Reduced Read-Lock Contention:** `ReentrantReadWriteLock` protects index mutations. My first version re-acquired the read lock for every term lookup inside a query (nested re-entrant locking), which caused heavy CAS contention. `withReadLock` now takes the lock once and hands the query an internal `UnlockedSnapshotReader` view. In my local stress test (32 readers + 4 writers) this raised throughput from 928 to 21,420 ops/sec.
- **Two-Tier Caching + O(1) Global Invalidation:** Custom `HashMap` + doubly-linked-list L1 LRU cache with lazy TTL paired with fail-open Redis L2 JSON caching and automatic L2→L1 promotion. Atomic Redis `INCR` index epochs (`search:v{N}:query:limit`) invalidate stale L2 entries in **O(1)** without blocking `FLUSHDB`/`KEYS *`.
- **Live Multi-Node Sync & Failover:** Pluggable `IndexEventBus` supporting `redis` (default in Docker Compose—live Redis Pub/Sub broadcast across replicas with read-your-own-writes), `local` (single-node dev), and `batch` (zero-downtime rolling restart). Nginx round-robins across `engine-1` and `engine-2` with automatic upstream failover.
- **Interactive React UI:** Debounced Trie autocomplete (`AbortController` + keyboard navigation), highlighted BM25 result cards, full document viewer modal (`GET /api/docs/{id}`), live upload modal, and a real-time telemetry bar (`servedBy`, `cacheStatus`, `latencyMs`, `indexVersion`, indexed/DB counts).

---

## Performance Benchmarks

Measured on my laptop with **Java 25** against a reproducible **5,000-document corpus** (10,943 unique Trie terms) using [`scripts/run-benchmark.ps1`](./scripts/run-benchmark.ps1).

> **What these numbers measure:** the benchmark ([`SearchEngineBenchmark.java`](./backend/src/test/java/com/searchengine/benchmark/SearchEngineBenchmark.java)) calls the service layer directly, **in-process**. It does not include HTTP, Nginx, JSON serialization, or Redis network round-trips. The "L1 hit" row is a lookup in the in-memory LRU cache. End-to-end HTTP latency is higher and is not measured here yet.

| Workload | Metric | Result |
| :--- | :--- | :--- |
| **Corpus Indexing** (5,000 docs: Index + Trie) | Total Time / Throughput | **295 ms** (**~16,958 docs/sec**) |
| **BM25 search, in-process (cache miss)** | p50 / p95 / p99 / QPS | **1.95 ms** / **2.56 ms** / **3.12 ms** / **500 QPS** |
| **BM25 search, in-process (in-memory L1 hit)** | p50 / p99 | **0.0006 ms** / **0.0010 ms** |
| **Hybrid Trie Autocomplete (Cache MISS)** | p50 / p99 / QPS | **0.021 ms** / **0.038 ms** (**66,410 QPS**) |
| **Concurrent Mixed Load (32 Readers + 4 Writers)** | 32,400 ops, no errors or deadlocks | **21,420 ops/sec** (was 928 ops/sec before the nested read-lock fix) |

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

## Run the Replicated Stack (Nginx + 2 Engines + Redis + PostgreSQL + React UI)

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

## Limitations and Next Steps

- **No sharding:** each engine node keeps the full index in memory, so index size is limited by one node's RAM. Partitioning the index across nodes is the next big step.
- **Small corpus:** tested with 5,000 documents. Behaviour at millions of documents is untested.
- **Benchmarks are in-process and local:** I still need to add an end-to-end HTTP load test through Nginx (k6).
- **Simple stemmer:** a rule-based English suffix stripper, not Porter/Snowball.

---

## Deep-Dive Documentation

See **[docs/README.md](./docs/README.md)** for full technical walkthroughs:
- End-to-end architecture & data flow traces
- BM25, Text Analysis, and Hybrid Trie algorithms from scratch
- Multithreading (`ReentrantReadWriteLock`), custom `L1LruCache`, and Redis L2 caching
- Exhaustive class-by-class & method-by-method backend + React reference
- Line-by-line explanations of `Dockerfile`, `nginx.conf`, `docker-compose.yml`, and scripts

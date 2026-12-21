# Changelog

Dates are the actual commit dates. Entries before Dec 12, 2026 were committed in my local repository before this GitHub repo existed.

## 2026-12-21
- Changed the wording from "distributed" to "replicated": both engine nodes hold the full index, and there is no sharding yet.
- Benchmarks section now says the numbers are in-process (no HTTP), and the latency claims are scoped to match.
- Added a "Limitations and Next Steps" section.
- Added GitHub Actions CI (backend tests and frontend build).

## 2026-12-12: first push to GitHub
- Redis Pub/Sub live index sync between engine nodes, with versioned cache epochs.
- Fixed nested read-lock contention inside `withReadLock`: a query now takes the read lock once and uses an unlocked snapshot view.
- Document viewer modal in the UI.
- Reproducible 5,000-document benchmark harness.

## 2026-11-24 (local)
- Phase 0: Spring Boot 4 + Java 25 skeleton with PostgreSQL persistence.
- Phase 1: text analyzer, field-weighted inverted index, BM25 search.
- Phase 2: Trie autocomplete and `/api/autocomplete`.
- Phase 3: `ReentrantReadWriteLock` thread safety, custom L1 LRU cache, concurrency stress tests.
- Phase 4: React + Vite frontend.
- Phase 5: Redis L2 cache, batch sync, Nginx load balancer, Docker Compose stack.
- Docs and seed script.

# Distributed Search Engine

A modular, distributed full-text search engine built from scratch in **Java 25 + Spring Boot 4**, featuring Okapi BM25 ranking, Hybrid Trie autocomplete, thread-safe in-memory indexing (`ReentrantReadWriteLock`), custom thread-safe L1 LRU caching, Redis L2 global caching, Nginx load balancing across 2 engine containers, and a React + Vite frontend.

## Complete Technical Documentation

See **[docs/README.md](./docs/README.md)** for deep-dive guides covering:
- End-to-end architecture & data flow traces
- BM25, Text Analysis, and Hybrid Trie algorithms from scratch
- Multithreading (`ReentrantReadWriteLock`), custom `L1LruCache`, and Redis L2 caching
- Exhaustive class-by-class & method-by-method backend + React reference
- Line-by-line explanations of `Dockerfile`, `nginx.conf`, `docker-compose.yml`, and scripts

---

## Run Full Distributed Stack (`v1.0` — Nginx + 2 Engines + Redis + PostgreSQL + React UI)

### 1. Build & Launch All 5 Containers
```powershell
docker compose up -d --build
```
- **Web UI & API Gateway (Nginx):** http://localhost
- **Health Endpoint:** http://localhost/api/health

### 2. Zero-Downtime Rolling Index Refresh
In `v1.0` (`SYNC_PROVIDER=batch`), newly uploaded documents persist immediately to PostgreSQL without causing split-brain between `engine-1` and `engine-2`. Run the rolling refresh script to rebuild both engines' in-memory indexes with zero downtime:
```powershell
.\scripts\rolling-refresh.ps1
```

---

## Local Development Mode (Single Node)

### 1. Start PostgreSQL
```powershell
docker compose up -d postgres
```

### 2. Run Backend Tests & Server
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

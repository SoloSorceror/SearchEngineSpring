# Distributed Search Engine

A modular, distributed full-text search engine built from scratch in **Java 25 + Spring Boot 4**, featuring BM25 ranking, Hybrid Trie autocomplete, thread-safe in-memory indexing (`ReentrantReadWriteLock`), custom thread-safe L1 LRU caching, Redis L2 global caching, Nginx load balancing, and live cross-node synchronization.

## Local Development Quickstart (Phases 0–4)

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

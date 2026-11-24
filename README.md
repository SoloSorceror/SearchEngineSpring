# Distributed Search Engine

A modular, distributed full-text search engine built from scratch in **Java 25 + Spring Boot 4**, featuring BM25 ranking, Trie autocomplete, thread-safe in-memory indexing, two-tier L1 (custom LRU) + L2 (Redis) caching, Nginx load balancing, and live cross-node synchronization.

## Phase 0 Quickstart

### 1. Start PostgreSQL
```powershell
docker compose up -d postgres
```

### 2. Run Automated Tests
```powershell
cd backend
mvn test
```

### 3. Run Backend Locally
```powershell
cd backend
mvn spring-boot:run
```

- **Health Check:** http://localhost:8080/api/health
- **Swagger UI:** http://localhost:8080/swagger-ui/index.html

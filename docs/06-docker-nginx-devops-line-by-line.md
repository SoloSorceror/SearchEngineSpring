# 06 — Docker, Nginx & DevOps Line-by-Line Guide

Every line of configuration across our Dockerfiles, `.dockerignore` files, `nginx.conf`, `docker-compose.yml`, and PowerShell automation scripts is explained below.

---

## 1. `backend/Dockerfile` (Line-by-Line)

```dockerfile
FROM maven:3-eclipse-temurin-25 AS build
WORKDIR /app

COPY pom.xml .
RUN mvn -B dependency:go-offline

COPY src ./src
RUN mvn -B package -DskipTests

FROM eclipse-temurin:25-jre-alpine
WORKDIR /app

RUN addgroup -S appgroup && adduser -S appuser -G appgroup
COPY --from=build /app/target/*.jar app.jar
RUN chown appuser:appgroup app.jar

USER appuser
EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
```

- **Line 1 (`FROM maven:3-eclipse-temurin-25 AS build`):** Starts Stage 1 (the builder stage) using an official image containing Maven 3 + OpenJDK 25. Naming it `build` lets Stage 2 copy artifacts out of it without keeping Maven or source files in the final image.
- **Line 2 (`WORKDIR /app`):** Sets `/app` as the working directory inside the build container.
- **Line 4–5 (`COPY pom.xml .` + `RUN mvn -B dependency:go-offline`):** **Docker Layer Caching trick!** Copying `pom.xml` *before* `src/` means Docker caches all downloaded Maven JARs in this layer. When you edit Java code later, Docker skips re-downloading dependencies! `-B` runs Maven in non-interactive batch mode.
- **Line 7–8 (`COPY src ./src` + `RUN mvn -B package -DskipTests`):** Copies Java source/resources and packages the runnable Spring Boot fat JAR into `/app/target/`. (`-DskipTests` skips JUnit during `docker build` since tests run in CI/`mvn test` prior to image packaging.)
- **Line 10–11 (`FROM eclipse-temurin:25-jre-alpine` + `WORKDIR /app`):** Starts Stage 2 (the runtime image) with *only* Java 25 JRE on lightweight Alpine Linux (~200 MB smaller than the JDK + Maven builder!).
- **Line 13 (`RUN addgroup -S appgroup && adduser -S appuser -G appgroup`):** Security best practice — creates a dedicated non-root system group and user (`appuser`).
- **Line 14–15 (`COPY --from=build ...` + `RUN chown ...`):** Copies only the compiled fat JAR from Stage 1 and assigns ownership to `appuser`.
- **Line 17 (`USER appuser`):** Drops root privileges so the JVM runs as an unprivileged user.
- **Line 18 (`EXPOSE 8080`):** Documents that the container listens on TCP port `8080`.
- **Line 20 (`ENTRYPOINT ["java", "-jar", "/app/app.jar"]`):** Launches Spring Boot as PID 1 (exec form ensures Unix `SIGTERM` reaches Java directly for `server.shutdown: graceful`).

---

## 2. `backend/.dockerignore` & Root `.dockerignore`

- **`backend/.dockerignore` (`target/`, `*.log`, `.idea/`, `.vscode/`):** Prevents local Maven build artifacts and IDE folders from being sent to the Docker daemon build context and ensures the container compiles a clean `target/` inside Linux.
- **Root `.dockerignore` (`.git`, `backend/target`, `frontend/node_modules`, `frontend/dist`, `*.log`, `.env`):** Crucial for `nginx/Dockerfile` (whose build context is `.`) so Docker doesn't copy hundreds of megabytes of Windows `node_modules/` or `.git/` history into the build context before `npm ci`.

---

## 3. `nginx/Dockerfile` (Line-by-Line)

```dockerfile
FROM node:22-alpine AS frontend-build
WORKDIR /app

COPY frontend/package*.json ./
RUN npm ci

COPY frontend/ ./
RUN npm run build

FROM nginx:1.27-alpine
COPY nginx/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=frontend-build /app/dist /usr/share/nginx/html

EXPOSE 80
```

- **Line 1–2 (`FROM node:22-alpine AS frontend-build` + `WORKDIR /app`):** Stage 1 uses Node 22 on Alpine to compile React + Vite.
- **Line 4–5 (`COPY frontend/package*.json ./` + `RUN npm ci`):** Caches npm packages using the lockfile (`npm ci` = deterministic clean install) as long as `package.json` / `package-lock.json` don't change.
- **Line 7–8 (`COPY frontend/ ./` + `RUN npm run build`):** Copies React source and outputs minified production assets to `/app/dist`.
- **Line 10 (`FROM nginx:1.27-alpine`):** Stage 2 discards Node.js completely and starts from ultra-tiny Nginx 1.27 Alpine (~45 MB!).
- **Line 11 (`COPY nginx/nginx.conf /etc/nginx/conf.d/default.conf`):** Replaces Nginx's default site config with our load-balancer + SPA config.
- **Line 12 (`COPY --from=frontend-build /app/dist /usr/share/nginx/html`):** Places the compiled React `index.html` and JS/CSS bundles in Nginx's web root.
- **Line 14 (`EXPOSE 80`):** Exposes HTTP port `80`.

---

## 4. `nginx/nginx.conf` (Line-by-Line)

```nginx
upstream search_engines {
    server engine-1:8080 max_fails=2 fail_timeout=10s;
    server engine-2:8080 max_fails=2 fail_timeout=10s;
}

server {
    listen 80;
    server_name localhost;

    location /api/ {
        proxy_pass http://search_engines;
        proxy_http_version 1.1;
        proxy_next_upstream error timeout http_502 http_503 http_504;
        proxy_connect_timeout 2s;
        proxy_read_timeout 10s;

        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }

    location / {
        root /usr/share/nginx/html;
        index index.html;
        try_files $uri $uri/ /index.html;
    }
}
```

- **Lines 1–4 (`upstream search_engines`):** Defines a load-balanced backend pool resolved via Docker's internal DNS (`engine-1`, `engine-2`). Default strategy is **Round-Robin** (alternating `engine-1 -> engine-2 -> engine-1`).
  - `max_fails=2 fail_timeout=10s`: Passive health check — if a node fails 2 consecutive requests, Nginx marks it temporarily unavailable for 10 seconds before retrying it.
- **Lines 6–8 (`server { listen 80; server_name localhost; }`):** Listens on HTTP port 80 inside the container.
- **Lines 10–21 (`location /api/`):**
  - `proxy_pass http://search_engines;`: Forwards any `/api/...` request to the upstream pool, preserving the `/api/...` path.
  - `proxy_http_version 1.1;`: Uses HTTP/1.1 upstream connections.
  - `proxy_next_upstream error timeout http_502 http_503 http_504;`: **Zero-downtime failover!** If `engine-1` is restarting (connection refused or returns `503 STARTING` from `HealthController`), Nginx transparently retries the *same* client request on `engine-2`!
  - `proxy_connect_timeout 2s; proxy_read_timeout 10s;`: Fails fast (2s) if a node is down; caps slow read waits at 10s.
  - `proxy_set_header ...`: Preserves original `Host`, client IP (`X-Real-IP`, `X-Forwarded-For`), and scheme (`X-Forwarded-Proto`) for backend logging/CORS.
- **Lines 23–27 (`location /`):**
  - Serves built React files from `/usr/share/nginx/html`.
  - `try_files $uri $uri/ /index.html;`: Standard SPA fallback — serves matching static asset if present, otherwise serves `index.html`.

---

## 5. `docker-compose.yml` (Service-by-Service)

- **`postgres` (`postgres:16-alpine`, `search-postgres`):**
  - Maps `5432:5432` for optional local tools, initializes DB `searchengine` (`search_user` / `search_pass`), persists data in named volume `search_pg_data_v16`, and checks readiness every 5s via `pg_isready`.
- **`redis` (`redis:7-alpine`, `search-redis`):**
  - Maps `6379:6379` and verifies liveness with `redis-cli ping`.
- **`engine-1` & `engine-2` (`search-engine-backend:v1.0`):**
  - Built from `./backend`. Distinguished only by `INSTANCE_ID=engine-1` vs `engine-2`.
  - Configured with `DB_HOST=postgres`, `REDIS_HOST=redis`, `SYNC_PROVIDER=batch`, `L2_CACHE_ENABLED="true"`, `L2_CACHE_TTL_SECONDS=300`.
  - `depends_on` waits for `postgres` and `redis` (`condition: service_healthy`).
  - `healthcheck` polls `http://localhost:8080/api/health` (`start_period: 25s`, `interval: 5s`), returning healthy only after `StartupIndexLoader` finishes loading PostgreSQL into RAM (`200 UP`).
- **`nginx` (`search-nginx`):**
  - Built from `.` using `nginx/Dockerfile`, exposes host port `80:80`, waits until both `engine-1` and `engine-2` report `service_healthy`.

---

## 6. PowerShell Automation Scripts (`scripts/`)

### `scripts/rolling-refresh.ps1`
- `Wait-ForHealthy($ContainerName, $TimeoutSeconds)`: Polls `docker inspect --format='{{.State.Health.Status}}'` every 2s until the container reports `healthy` (throws if timeout expires).
- **Step `[1/2]`:** Runs `docker compose restart engine-1` (Nginx routes 100% traffic to `engine-2`), waits for `search-engine-1` to rebuild RAM from PostgreSQL and become `healthy`.
- **Step `[2/2]`:** Runs `docker compose restart engine-2` (updated `engine-1` serves all traffic), waits for `search-engine-2` to become `healthy`.

### `scripts/seed-docs.ps1`
- Accepts `-BaseUrl` (default `"http://localhost"`), defines 25 realistic Java/Spring/Redis/Kafka/Nginx/BM25/Trie documents, and `POST`s each JSON payload to `$BaseUrl/api/docs` with UTF-8 content type, printing each assigned auto-increment PostgreSQL ID.

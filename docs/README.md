# Distributed Search Engine — Complete Technical Documentation

Welcome to the complete engineering guide for the **Distributed Search Engine**. Everything in this folder is written so you can understand **every single class, method, algorithm, thread-safety mechanism, React hook, Dockerfile line, and Nginx directive** from first principles — and explain them confidently in Big Tech interviews.

---

## Recommended Reading Order

| File | What You Will Learn |
| :--- | :--- |
| [01-architecture-and-data-flows.md](./01-architecture-and-data-flows.md) | End-to-end system topology, pure-Java vs Spring architecture boundaries, step-by-step data flow traces for all 4 endpoints, and SOLID + Design Patterns mapping. |
| [02-algorithms-bm25-and-trie.md](./02-algorithms-bm25-and-trie.md) | Text analysis pipeline, field-weighted Inverted Index, Okapi BM25 math derived from scratch with a worked numerical example, and Hybrid Trie + Min-Heap Top-K + multi-word fallback. |
| [03-concurrency-and-two-tier-caching.md](./03-concurrency-and-two-tier-caching.md) | Multithreading under Tomcat, `ReentrantReadWriteLock` (`withReadLock` snapshots), decoupled Trie locking, from-scratch `L1LruCache` Doubly Linked List + TTL, and fail-open Redis L2 caching. |
| [04-backend-class-and-function-reference.md](./04-backend-class-and-function-reference.md) | **Complete file-by-file, function-by-function reference** for all 64 Java files, `application.yml`, and `pom.xml` — inputs, exact logic, and outputs. |
| [05-frontend-react-reference.md](./05-frontend-react-reference.md) | Complete breakdown of the React + Vite frontend (`App`, `SearchBar`, `SearchResults`, `TelemetryBar`, `UploadDocModal`, `useDebounce`, `searchClient`, Vite proxy, CSS). |
| [06-docker-nginx-devops-line-by-line.md](./06-docker-nginx-devops-line-by-line.md) | **Line-by-line explanation** of `backend/Dockerfile`, `nginx/Dockerfile`, `nginx/nginx.conf`, `.dockerignore`, `docker-compose.yml`, `rolling-refresh.ps1`, and `seed-docs.ps1`. |
| [07-testing-and-interview-qa.md](./07-testing-and-interview-qa.md) | Guide to the automated test suites (unit, integration, Redis Pub/Sub & version tracking, and concurrency stress tests) plus top Big Tech interview Q&A grounded in our exact code. |

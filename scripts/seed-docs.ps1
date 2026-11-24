param(
    [string]$BaseUrl = "http://localhost"
)

$ErrorActionPreference = 'Stop'

$docs = @(
    @{
        title = "Java Concurrency Deep Dive"
        information = "Java concurrency relies on thread-safe primitives like ReentrantReadWriteLock, AtomicLong, and ExecutorService. ReadWriteLock allows multiple parallel readers while giving writers exclusive access during index mutations."
    },
    @{
        title = "Java Virtual Threads and Structured Concurrency"
        information = "Modern Java 21 and Java 25 introduce lightweight virtual threads managed by the JVM, enabling high-throughput I/O services without blocking platform threads or exhausting thread pools."
    },
    @{
        title = "Java Collections and HashMap Internals"
        information = "HashMap in Java provides O(1) average lookup using hash buckets and balanced red-black trees under high collision. Combining HashMap with a doubly linked list powers an O(1) LRU cache."
    },
    @{
        title = "JavaScript and React Frontend Architecture"
        information = "Modern React applications use hooks like useState, useEffect, and debounced fetch calls with AbortController to deliver responsive autocomplete search experiences without race conditions."
    },
    @{
        title = "Spring Boot 4 Modular Auto Configuration"
        information = "Spring Boot 4 runs on Spring Framework 7 and Jakarta EE 11 with first-class Java 25 support. Dependency inversion keeps core business logic independent from web controllers and persistence."
    },
    @{
        title = "Spring Data JPA and PostgreSQL Best Practices"
        information = "Disable spring.jpa.open-in-view in Spring Boot services so database connections are released promptly after transactions commit. Always map JPA entities to immutable domain records."
    },
    @{
        title = "Redis L2 Global Caching Architecture"
        information = "Redis acts as a shared in-memory key-value store across distributed application nodes. Pairing a local L1 LRU cache with a Redis L2 cache reduces database load and cuts p99 latency."
    },
    @{
        title = "Redis Pub/Sub vs Redis Streams"
        information = "Redis Pub/Sub broadcasts lightweight real-time invalidation events to subscribed engine nodes, while Redis Streams provides an append-only durable log for replay after temporary disconnects."
    },
    @{
        title = "Apache Kafka Distributed Event Streaming"
        information = "Kafka stores durable partitioned event logs for high-throughput microservices. Giving each search replica its own consumer group turns Kafka into a replayable broadcast bus for live index updates."
    },
    @{
        title = "Nginx Load Balancing and Zero Downtime Failover"
        information = "Nginx distributes incoming HTTP traffic across upstream backend containers using round-robin balancing. Directives like max_fails, fail_timeout, and proxy_next_upstream keep traffic flowing during rolling restarts."
    },
    @{
        title = "Docker Multi-Stage Builds for Java"
        information = "Multi-stage Dockerfiles compile Maven projects inside a full JDK image and copy only the runnable JAR into a slim JRE Alpine runtime image, shrinking container size and improving security."
    },
    @{
        title = "Okapi BM25 Search Ranking Algorithm"
        information = "BM25 improves on TF-IDF by introducing term frequency saturation (k1) and document length normalization (b). Rare terms receive higher IDF weights, and boosting title fields surfaces the most relevant documents."
    },
    @{
        title = "Inverted Index Data Structure Explained"
        information = "An inverted index maps every normalized token to the list of document IDs and term frequencies where it appears, turning full-text search from an O(N) scan into fast postings lookups."
    },
    @{
        title = "Trie Prefix Trees for Autocomplete"
        information = "A Trie stores words and title phrases character by character so prefix lookups complete in O(L) time. Pairing subtree DFS with a bounded Min-Heap returns the top-K highest-weighted suggestions."
    },
    @{
        title = "Text Analysis Pipeline: Tokenization and Stemming"
        information = "Consistent text analysis runs lowercasing, regex tokenization, stop-word filtering, and suffix stemming at both index time and query time so searches like running match documents containing run."
    },
    @{
        title = "Two-Tier Cache Invalidation Strategies"
        information = "Global cache invalidation without blocking Redis uses versioned cache key epochs such as search:v15:query. Incrementing the index version atomically invalidates stale search results in O(1) time."
    },
    @{
        title = "LRU Cache vs W-TinyLFU Eviction"
        information = "A classic LRU cache uses a HashMap and doubly linked list but mutates node pointers on every read, requiring exclusive locking. Production libraries like Caffeine use W-TinyLFU and lock-free ring buffers."
    },
    @{
        title = "PostgreSQL Indexing and MVCC Concurrency"
        information = "PostgreSQL uses Multi-Version Concurrency Control so readers never block writers and writers never block readers. B-Tree indexes accelerate primary key lookups while BIGSERIAL guarantees unique auto-increment IDs."
    },
    @{
        title = "Distributed Systems CAP Theorem and Consistency"
        information = "Distributed systems balance consistency, availability, and partition tolerance. Eventual consistency with idempotent consumers lets search replicas converge cleanly after network partitions or node restarts."
    },
    @{
        title = "System Design Interview: Designing Typeahead Search"
        information = "Designing an autocomplete service requires low-latency prefix trees, debounced frontend requests, frequency-weighted Top-K ranking, and multi-tier caching to handle thousands of keystrokes per second."
    },
    @{
        title = "System Design Interview: Designing a Search Engine"
        information = "A production search engine separates document ingestion from query serving, maintains inverted indexes in memory, ranks candidates using BM25, and scales horizontally behind a reverse proxy."
    },
    @{
        title = "Kubernetes Probes and Graceful Shutdown"
        information = "Readiness probes ensure load balancers wait until startup index rebuilding finishes before routing traffic, while graceful shutdown drains active HTTP requests before stopping the container."
    },
    @{
        title = "REST API Error Handling and Bean Validation"
        information = "Centralized exception handling with @RestControllerAdvice converts Jakarta Bean Validation errors into structured JSON payloads with clear HTTP 400 fieldErrors instead of leaking stack traces."
    },
    @{
        title = "SOLID Principles in Backend Engineering"
        information = "Single Responsibility, Open/Closed, Liskov Substitution, Interface Segregation, and Dependency Inversion keep modular systems easy to test and allow swapping Redis or Kafka without rewriting core logic."
    },
    @{
        title = "Load Testing Search APIs with k6 and wrk"
        information = "Benchmarking p50, p95, and p99 latency under concurrent query load validates the impact of L1 and L2 caching and measures horizontal throughput gains across multiple search engine replicas."
    }
)

Write-Host "Seeding $($docs.Count) documents to $BaseUrl/api/docs..." -ForegroundColor Cyan
$uploaded = 0
foreach ($doc in $docs) {
    $json = $doc | ConvertTo-Json -Compress
    $res = Invoke-RestMethod -Uri "$BaseUrl/api/docs" -Method Post -ContentType "application/json; charset=utf-8" -Body $json
    $uploaded++
    Write-Host ("  [{0,2}/{1}] Saved Doc #{2}: {3}" -f $uploaded, $docs.Count, $res.id, $res.title)
}

Write-Host "Successfully seeded $uploaded documents!" -ForegroundColor Green

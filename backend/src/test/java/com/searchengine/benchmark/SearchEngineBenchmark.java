package com.searchengine.benchmark;

import com.searchengine.analysis.StandardTextAnalyzer;
import com.searchengine.analysis.TextAnalyzer;
import com.searchengine.autocomplete.TrieAutocompleteEngine;
import com.searchengine.cache.L1LruCache;
import com.searchengine.cache.NoOpSearchCache;
import com.searchengine.cache.TwoTierCacheManager;
import com.searchengine.domain.DocumentRecord;
import com.searchengine.index.InMemoryInvertedIndex;
import com.searchengine.ranking.Bm25Scorer;
import com.searchengine.service.CachedSearchResult;
import com.searchengine.service.DefaultAutocompleteService;
import com.searchengine.service.DefaultSearchService;
import com.searchengine.service.SnippetGenerator;
import com.searchengine.sync.LocalIndexVersionTracker;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Reproducible micro-benchmark for indexing, BM25 search, Hybrid Trie autocomplete,
 * L1 LRU caching, and concurrent ReadWriteLock throughput over a 5,000-document corpus.
 */
public final class SearchEngineBenchmark {

    private static final int CORPUS_SIZE = 5_000;
    private static final int SEARCH_UNCACHED_RUNS = 2_000;
    private static final int SEARCH_CACHED_RUNS = 20_000;
    private static final int AUTO_UNCACHED_RUNS = 2_000;
    private static final int AUTO_CACHED_RUNS = 20_000;

    private static final String[] TOPICS = {
            "Java Concurrency", "Spring Boot Microservices", "Redis Distributed Caching",
            "PostgreSQL Query Optimization", "Nginx Load Balancing", "Docker Container Security",
            "Kubernetes Readiness Probes", "Kafka Event Streaming", "Okapi BM25 Ranking",
            "Inverted Index Internals", "Hybrid Trie Autocomplete", "JVM Garbage Collection",
            "React Debounced Search", "REST API Validation", "Consistent Hashing Rings",
            "Distributed Locking Patterns", "MVCC Transaction Isolation", "HTTP KeepAlive Pooling",
            "Zero Downtime Deployment", "Two Tier Cache Invalidation", "Virtual Threads Scaling",
            "HashMap Treeify Collisions", "BTree Index Scans", "Rate Limiting Token Bucket"
    };

    private static final String[] VOCAB = {
            "java", "concurrency", "readwritelock", "reentrant", "threads", "virtual", "spring",
            "boot", "redis", "pubsub", "caching", "lru", "eviction", "ttl", "postgresql", "mvcc",
            "indexing", "btree", "nginx", "failover", "roundrobin", "upstream", "docker", "alpine",
            "kubernetes", "probes", "graceful", "shutdown", "kafka", "streams", "partitions",
            "replication", "bm25", "ranking", "scoring", "idf", "saturation", "inverted", "postings",
            "tokenizer", "stemmer", "stopwords", "trie", "prefix", "minheap", "topk", "autocomplete",
            "snippet", "highlighting", "latency", "throughput", "p99", "benchmark", "microservices",
            "idempotent", "consistency", "eventual", "epoch", "versioning", "invalidation", "atomic",
            "snapshot", "lockfree", "hashmap", "linkedlist", "react", "debounce", "abortcontroller",
            "telemetry", "serialization", "jackson", "validation", "hibernate", "jpa", "transactions",
            "connection", "pooling", "hikari", "backpressure", "circuit", "breaker", "failopen",
            "observability", "metrics", "sharding", "quorum", "consensus", "raft", "gossip", "grpc",
            "http2", "websocket", "compression", "gzip", "tls", "oauth", "jwt", "pagination", "cursor"
    };

    private static final String[] QUERIES = {
            "java concurrency readwritelock",
            "redis caching invalidation",
            "bm25 ranking inverted index",
            "nginx failover load balancing",
            "postgresql mvcc transactions",
            "trie prefix autocomplete minheap",
            "spring boot virtual threads",
            "kafka streams replication",
            "docker alpine kubernetes probes",
            "lru eviction latency throughput",
            "react debounce abortcontroller",
            "consistent hashing sharding"
    };

    private static final String[] PREFIXES = {
            "jav", "red", "bm", "ngi", "post", "tri", "spr", "kaf", "doc", "lat", "con", "cac"
    };

    private SearchEngineBenchmark() {
    }

    public static void main(String[] args) throws InterruptedException {
        List<DocumentRecord> corpus = generateCorpus(CORPUS_SIZE);
        TextAnalyzer analyzer = StandardTextAnalyzer.defaultAnalyzer();
        InMemoryInvertedIndex index = new InMemoryInvertedIndex(analyzer);
        TrieAutocompleteEngine trie = new TrieAutocompleteEngine();
        Bm25Scorer scorer = new Bm25Scorer();
        SnippetGenerator snippetGenerator = new SnippetGenerator();
        LocalIndexVersionTracker versionTracker = new LocalIndexVersionTracker();

        // 1. Indexing benchmark
        long indexStart = System.nanoTime();
        index.indexAll(corpus);
        long indexOnlyNanos = System.nanoTime() - indexStart;

        long trieStart = System.nanoTime();
        trie.indexAll(corpus);
        long trieOnlyNanos = System.nanoTime() - trieStart;

        double totalIndexMs = (indexOnlyNanos + trieOnlyNanos) / 1_000_000.0;
        double indexOnlyMs = indexOnlyNanos / 1_000_000.0;
        double trieOnlyMs = trieOnlyNanos / 1_000_000.0;
        double docsPerSec = CORPUS_SIZE / (totalIndexMs / 1000.0);

        // Services: uncached (NoOp L1+L2) vs L1 cached
        DefaultSearchService uncachedSearch = new DefaultSearchService(
                analyzer, index, scorer, snippetGenerator,
                new TwoTierCacheManager<>(new NoOpSearchCache<>(), new NoOpSearchCache<>()),
                versionTracker
        );
        DefaultSearchService cachedSearch = new DefaultSearchService(
                analyzer, index, scorer, snippetGenerator,
                new TwoTierCacheManager<>(new L1LruCache<>(256, Duration.ofMinutes(5)), new NoOpSearchCache<>()),
                versionTracker
        );
        DefaultAutocompleteService uncachedAuto = new DefaultAutocompleteService(
                trie,
                new TwoTierCacheManager<>(new NoOpSearchCache<>(), new NoOpSearchCache<>()),
                versionTracker
        );
        DefaultAutocompleteService cachedAuto = new DefaultAutocompleteService(
                trie,
                new TwoTierCacheManager<>(new L1LruCache<>(256, Duration.ofMinutes(5)), new NoOpSearchCache<>()),
                versionTracker
        );

        // Warmup JVM
        for (int i = 0; i < 500; i++) {
            uncachedSearch.search(QUERIES[i % QUERIES.length], 10);
            cachedSearch.search(QUERIES[i % QUERIES.length], 10);
            uncachedAuto.suggest(PREFIXES[i % PREFIXES.length], 5);
            cachedAuto.suggest(PREFIXES[i % PREFIXES.length], 5);
        }

        // 2. Uncached BM25 search benchmark
        long[] uncachedSearchNanos = new long[SEARCH_UNCACHED_RUNS];
        long s1Start = System.nanoTime();
        for (int i = 0; i < SEARCH_UNCACHED_RUNS; i++) {
            long t0 = System.nanoTime();
            uncachedSearch.search(QUERIES[i % QUERIES.length], 10);
            uncachedSearchNanos[i] = System.nanoTime() - t0;
        }
        double uncachedSearchQps = SEARCH_UNCACHED_RUNS / ((System.nanoTime() - s1Start) / 1_000_000_000.0);

        // 3. L1 Cached BM25 search benchmark
        long[] cachedSearchNanos = new long[SEARCH_CACHED_RUNS];
        long s2Start = System.nanoTime();
        for (int i = 0; i < SEARCH_CACHED_RUNS; i++) {
            long t0 = System.nanoTime();
            cachedSearch.search(QUERIES[i % QUERIES.length], 10);
            cachedSearchNanos[i] = System.nanoTime() - t0;
        }
        double cachedSearchQps = SEARCH_CACHED_RUNS / ((System.nanoTime() - s2Start) / 1_000_000_000.0);

        // 4. Uncached Trie autocomplete benchmark
        long[] uncachedAutoNanos = new long[AUTO_UNCACHED_RUNS];
        long a1Start = System.nanoTime();
        for (int i = 0; i < AUTO_UNCACHED_RUNS; i++) {
            long t0 = System.nanoTime();
            uncachedAuto.suggest(PREFIXES[i % PREFIXES.length], 5);
            uncachedAutoNanos[i] = System.nanoTime() - t0;
        }
        double uncachedAutoQps = AUTO_UNCACHED_RUNS / ((System.nanoTime() - a1Start) / 1_000_000_000.0);

        // 5. L1 Cached Trie autocomplete benchmark
        long[] cachedAutoNanos = new long[AUTO_CACHED_RUNS];
        long a2Start = System.nanoTime();
        for (int i = 0; i < AUTO_CACHED_RUNS; i++) {
            long t0 = System.nanoTime();
            cachedAuto.suggest(PREFIXES[i % PREFIXES.length], 5);
            cachedAutoNanos[i] = System.nanoTime() - t0;
        }
        double cachedAutoQps = AUTO_CACHED_RUNS / ((System.nanoTime() - a2Start) / 1_000_000_000.0);

        // 6. Concurrent mixed workload (32 readers + 4 writers)
        int readerThreads = 32;
        int writerThreads = 4;
        int opsPerReader = 500;
        int docsPerWriter = 100;
        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch doneGate = new CountDownLatch(readerThreads + writerThreads);
        ConcurrentLinkedQueue<Throwable> errors = new ConcurrentLinkedQueue<>();
        AtomicLong completedOps = new AtomicLong(0L);

        try (ExecutorService pool = Executors.newFixedThreadPool(readerThreads + writerThreads)) {
            for (int w = 0; w < writerThreads; w++) {
                final int writerId = w;
                pool.submit(() -> {
                    try {
                        startGate.await();
                        for (int i = 0; i < docsPerWriter; i++) {
                            long docId = CORPUS_SIZE + (writerId * 10_000L) + i + 1;
                            DocumentRecord doc = new DocumentRecord(
                                    docId,
                                    "Live Distributed Update " + docId,
                                    "Concurrent ReadWriteLock ingestion with Redis PubSub cache epoch sync",
                                    Instant.now()
                            );
                            index.indexDocument(doc);
                            trie.indexDocument(doc);
                            versionTracker.incrementVersion();
                            completedOps.incrementAndGet();
                        }
                    } catch (Throwable t) {
                        errors.add(t);
                    } finally {
                        doneGate.countDown();
                    }
                });
            }

            for (int r = 0; r < readerThreads; r++) {
                final int readerId = r;
                pool.submit(() -> {
                    try {
                        startGate.await();
                        for (int i = 0; i < opsPerReader; i++) {
                            cachedSearch.search(QUERIES[(readerId + i) % QUERIES.length], 10);
                            cachedAuto.suggest(PREFIXES[(readerId + i) % PREFIXES.length], 5);
                            completedOps.addAndGet(2);
                        }
                    } catch (Throwable t) {
                        errors.add(t);
                    } finally {
                        doneGate.countDown();
                    }
                });
            }

            long concStart = System.nanoTime();
            startGate.countDown();
            boolean finished = doneGate.await(60, TimeUnit.SECONDS);
            double concSeconds = (System.nanoTime() - concStart) / 1_000_000_000.0;
            double concOpsPerSec = completedOps.get() / concSeconds;

            Stats sMiss = Stats.from(uncachedSearchNanos);
            Stats sHit = Stats.from(cachedSearchNanos);
            Stats aMiss = Stats.from(uncachedAutoNanos);
            Stats aHit = Stats.from(cachedAutoNanos);
            double p99ReductionPct = (1.0 - (sHit.p99Ms / sMiss.p99Ms)) * 100.0;

            System.out.println("=================================================================");
            System.out.println(" Distributed Search Engine - Reproducible Benchmark Report");
            System.out.println("=================================================================");
            System.out.printf("Corpus Size          : %,d documents (%,d unique Trie terms)%n",
                    CORPUS_SIZE, trie.getIndexedTermCount());
            System.out.printf("Indexing Total       : %.2f ms (Index: %.2f ms | Trie: %.2f ms) -> %,.0f docs/sec%n",
                    totalIndexMs, indexOnlyMs, trieOnlyMs, docsPerSec);
            System.out.println("-----------------------------------------------------------------");
            System.out.printf("BM25 Search (MISS)   : p50=%.3f ms | p95=%.3f ms | p99=%.3f ms | %,.0f QPS%n",
                    sMiss.p50Ms, sMiss.p95Ms, sMiss.p99Ms, uncachedSearchQps);
            System.out.printf("BM25 Search (L1_HIT) : p50=%.4f ms | p95=%.4f ms | p99=%.4f ms | %,.0f QPS%n",
                    sHit.p50Ms, sHit.p95Ms, sHit.p99Ms, cachedSearchQps);
            System.out.printf("L1 Cache p99 Gain    : %.2f%% latency reduction (%.3f ms -> %.4f ms)%n",
                    p99ReductionPct, sMiss.p99Ms, sHit.p99Ms);
            System.out.println("-----------------------------------------------------------------");
            System.out.printf("Trie Auto (MISS)     : p50=%.3f ms | p95=%.3f ms | p99=%.3f ms | %,.0f QPS%n",
                    aMiss.p50Ms, aMiss.p95Ms, aMiss.p99Ms, uncachedAutoQps);
            System.out.printf("Trie Auto (L1_HIT)   : p50=%.4f ms | p95=%.4f ms | p99=%.4f ms | %,.0f QPS%n",
                    aHit.p50Ms, aHit.p95Ms, aHit.p99Ms, cachedAutoQps);
            System.out.println("-----------------------------------------------------------------");
            System.out.printf("Concurrent (32R+4W)  : %,d ops in %.2f s -> %,.0f ops/sec (finished=%s, errors=%d, finalDocs=%,d)%n",
                    completedOps.get(), concSeconds, concOpsPerSec, finished, errors.size(), index.getDocumentCount());
            System.out.println("=================================================================");
        }
    }

    private static List<DocumentRecord> generateCorpus(int count) {
        Random rng = new Random(42L);
        List<DocumentRecord> docs = new ArrayList<>(count);
        Instant base = Instant.parse("2026-01-01T00:00:00Z");

        for (int i = 1; i <= count; i++) {
            String topic = TOPICS[i % TOPICS.length];
            String title = topic + " Engineering Guide Part " + i;
            StringBuilder body = new StringBuilder(320);
            body.append(topic).append(" covers ");
            int words = 35 + rng.nextInt(25);
            for (int w = 0; w < words; w++) {
                if (w > 0) {
                    body.append(' ');
                }
                body.append(VOCAB[rng.nextInt(VOCAB.length)]);
            }
            docs.add(new DocumentRecord((long) i, title, body.toString(), base.plusSeconds(i)));
        }
        return docs;
    }

    private record Stats(double p50Ms, double p95Ms, double p99Ms) {
        static Stats from(long[] samplesNanos) {
            long[] sorted = Arrays.copyOf(samplesNanos, samplesNanos.length);
            Arrays.sort(sorted);
            return new Stats(
                    percentile(sorted, 0.50) / 1_000_000.0,
                    percentile(sorted, 0.95) / 1_000_000.0,
                    percentile(sorted, 0.99) / 1_000_000.0
            );
        }

        private static long percentile(long[] sorted, double p) {
            int idx = Math.min(sorted.length - 1, (int) Math.ceil(p * sorted.length) - 1);
            return sorted[Math.max(0, idx)];
        }
    }
}

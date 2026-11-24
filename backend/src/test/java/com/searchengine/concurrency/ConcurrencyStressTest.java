package com.searchengine.concurrency;

import static org.assertj.core.api.Assertions.assertThat;

import com.searchengine.analysis.StandardTextAnalyzer;
import com.searchengine.analysis.TextAnalyzer;
import com.searchengine.autocomplete.TrieAutocompleteEngine;
import com.searchengine.cache.L1LruCache;
import com.searchengine.domain.DocumentRecord;
import com.searchengine.index.InMemoryInvertedIndex;
import com.searchengine.ranking.Bm25Scorer;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ConcurrencyStressTest {

    @Test
    void concurrentReadersAndWritersCompleteWithoutRaceConditionsOrDeadlocks() throws InterruptedException {
        TextAnalyzer analyzer = StandardTextAnalyzer.defaultAnalyzer();
        InMemoryInvertedIndex index = new InMemoryInvertedIndex(analyzer);
        TrieAutocompleteEngine trie = new TrieAutocompleteEngine();
        L1LruCache<String, List<Long>> cache = new L1LruCache<>(16, Duration.ofSeconds(30));
        Bm25Scorer scorer = new Bm25Scorer();

        int writerThreads = 8;
        int docsPerWriter = 25; // 200 total documents
        int readerThreads = 32;
        int readsPerThread = 120;

        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch doneGate = new CountDownLatch(writerThreads + readerThreads);
        ConcurrentLinkedQueue<Throwable> errors = new ConcurrentLinkedQueue<>();
        AtomicInteger completedReads = new AtomicInteger(0);

        try (ExecutorService pool = Executors.newFixedThreadPool(writerThreads + readerThreads)) {
            for (int w = 0; w < writerThreads; w++) {
                final int writerId = w;
                pool.submit(() -> {
                    try {
                        startGate.await();
                        for (int i = 0; i < docsPerWriter; i++) {
                            long docId = (writerId * 1000L) + i + 1L;
                            DocumentRecord doc = new DocumentRecord(
                                    docId,
                                    "Java Concurrency Guide " + docId,
                                    "ReentrantReadWriteLock and Redis caching scale distributed search " + docId,
                                    Instant.now()
                            );
                            index.indexDocument(doc);
                            trie.indexDocument(doc);
                            cache.invalidate("java");
                        }
                    } catch (Throwable t) {
                        errors.add(t);
                    } finally {
                        doneGate.countDown();
                    }
                });
            }

            List<String> queryTerms = analyzer.analyze("java concurrency");
            for (int r = 0; r < readerThreads; r++) {
                final int readerId = r;
                pool.submit(() -> {
                    try {
                        startGate.await();
                        for (int i = 0; i < readsPerThread; i++) {
                            String cacheKey = "q-" + ((readerId + i) % 24);
                            cache.get(cacheKey).orElseGet(() -> {
                                List<Long> snapshotIds = index.withReadLock(reader -> {
                                    Set<Long> candidates = reader.findCandidateDocIds(queryTerms);
                                    for (Long id : candidates) {
                                        double score = scorer.score(id, queryTerms, reader);
                                        if (Double.isNaN(score) || Double.isInfinite(score)) {
                                            throw new AssertionError("Invalid BM25 score: " + score);
                                        }
                                    }
                                    return List.copyOf(candidates);
                                });
                                cache.put(cacheKey, snapshotIds);
                                return snapshotIds;
                            });

                            trie.suggest("jav", 5);
                            completedReads.incrementAndGet();
                        }
                    } catch (Throwable t) {
                        errors.add(t);
                    } finally {
                        doneGate.countDown();
                    }
                });
            }

            startGate.countDown();
            boolean finished = doneGate.await(30, TimeUnit.SECONDS);
            assertThat(finished).isTrue();
        }

        assertThat(errors).isEmpty();
        assertThat(completedReads.get()).isEqualTo(readerThreads * readsPerThread);
        assertThat(index.getDocumentCount()).isEqualTo(writerThreads * docsPerWriter);
        assertThat(trie.getIndexedTermCount()).isGreaterThan(0);
        assertThat(cache.size()).isLessThanOrEqualTo(16);
    }
}

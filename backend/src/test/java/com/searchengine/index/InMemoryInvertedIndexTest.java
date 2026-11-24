package com.searchengine.index;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.searchengine.analysis.StandardTextAnalyzer;
import com.searchengine.domain.DocumentRecord;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class InMemoryInvertedIndexTest {

    private InMemoryInvertedIndex index;

    @BeforeEach
    void setUp() {
        index = new InMemoryInvertedIndex(StandardTextAnalyzer.defaultAnalyzer());
    }

    @Test
    void indexesTitleAndBodySeparatelyAndComputesAverageLengths() {
        index.indexDocument(new DocumentRecord(1L, "Java Locks", "ReentrantReadWriteLock prevents race conditions", Instant.now()));
        index.indexDocument(new DocumentRecord(2L, "Redis Cache", "Global cache stores search results", Instant.now()));

        assertThat(index.getDocumentCount()).isEqualTo(2);
        assertThat(index.getTermFrequency(SearchField.TITLE, "java", 1L)).isEqualTo(1);
        assertThat(index.getTermFrequency(SearchField.BODY, "java", 1L)).isEqualTo(0);
        assertThat(index.getDocumentFrequency(SearchField.BODY, "cach")).isZero(); // 'cache' has length 5, no 'es' suffix -> stays 'cache'
        assertThat(index.getDocumentFrequency(SearchField.BODY, "cache")).isEqualTo(1);

        assertThat(index.getDocumentLength(SearchField.TITLE, 1L)).isEqualTo(2);
        assertThat(index.getDocumentLength(SearchField.TITLE, 2L)).isEqualTo(2);
        assertThat(index.getAverageDocumentLength(SearchField.TITLE)).isEqualTo(2.0);
        assertThat(index.getAverageDocumentLength(SearchField.BODY)).isEqualTo(4.5);
    }

    @Test
    void findCandidateDocIdsReturnsUnionAcrossFields() {
        index.indexDocument(new DocumentRecord(1L, "Java Concurrency", "Threads and locks", Instant.now()));
        index.indexDocument(new DocumentRecord(2L, "Docker Guide", "Nginx load balancing", Instant.now()));
        index.indexDocument(new DocumentRecord(3L, "Search Ranking", "BM25 uses Java collections", Instant.now()));

        assertThat(index.findCandidateDocIds(List.of("java", "nginx")))
                .containsExactlyInAnyOrder(1L, 2L, 3L);
    }

    @Test
    void indexingSameDocumentIdTwiceIsIdempotent() {
        DocumentRecord doc = new DocumentRecord(10L, "Java Streams", "Lazy pipelines in Java", Instant.now());
        index.indexDocument(doc);
        index.indexDocument(doc);

        assertThat(index.getDocumentCount()).isEqualTo(1);
        assertThat(index.getTermFrequency(SearchField.BODY, "java", 10L)).isEqualTo(1);
        assertThat(index.getAverageDocumentLength(SearchField.BODY)).isEqualTo(3.0);
    }

    @Test
    void clearResetsAllCorpusStateAndRejectsNullId() {
        index.indexDocument(new DocumentRecord(1L, "Title", "Body text", Instant.now()));
        index.clear();

        assertThat(index.getDocumentCount()).isZero();
        assertThat(index.getAverageDocumentLength(SearchField.TITLE)).isZero();
        assertThat(index.findCandidateDocIds(List.of("title"))).isEmpty();

        assertThatThrownBy(() -> index.indexDocument(new DocumentRecord(null, "No ID", "Body", Instant.now())))
                .isInstanceOf(IllegalArgumentException.class);
    }
}

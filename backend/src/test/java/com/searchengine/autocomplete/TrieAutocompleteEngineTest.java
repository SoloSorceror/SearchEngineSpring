package com.searchengine.autocomplete;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.searchengine.domain.DocumentRecord;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TrieAutocompleteEngineTest {

    private TrieAutocompleteEngine engine;

    @BeforeEach
    void setUp() {
        engine = new TrieAutocompleteEngine();
    }

    @Test
    void ranksFullTitlesAndTitleWordsAboveBodyWordsUsingHybridWeights() {
        engine.indexDocument(new DocumentRecord(1L, "Java Concurrency Deep Dive", "Threads and locks", Instant.now()));
        engine.indexDocument(new DocumentRecord(2L, "Backend Notes", "JavaScript and Java caching tips", Instant.now()));

        // 'java' has +3 from doc 1 title and +1 from doc 2 body (4)
        // 'java concurrency deep dive' has +5 from doc 1 title phrase
        // 'javascript' has +1 from doc 2 body
        List<String> suggestions = engine.suggest("jav", 5);

        assertThat(suggestions).containsExactly(
                "java concurrency deep dive",
                "java",
                "javascript"
        );
    }

    @Test
    void preservesNaturalUnstemmedWordsAndExcludesStopWords() {
        engine.indexDocument(new DocumentRecord(1L, "Redis Caching", "Distributed indexing and the caching layer", Instant.now()));

        assertThat(engine.suggest("cach", 5)).containsExactly("caching");
        assertThat(engine.suggest("index", 5)).containsExactly("indexing");
        assertThat(engine.suggest("th", 5)).isEmpty();
    }

    @Test
    void respectsLimitAndAppliesAlphabeticalTieBreaking() {
        engine.indexDocument(new DocumentRecord(1L, "Notes", "zeta alpha beta gamma", Instant.now()));

        List<String> topTwo = engine.suggest("", 2);
        assertThat(topTwo).isEmpty();

        engine.indexDocument(new DocumentRecord(2L, "Guide", "kafka kubernetes kustomize", Instant.now()));
        // 'kafka', 'kubernetes', 'kustomize' each have weight 1 -> tie-break alphabetically
        assertThat(engine.suggest("k", 2)).containsExactly("kafka", "kubernetes");
    }

    @Test
    void supportsBothMultiWordTitleMatchAndLastTokenFallback() {
        engine.indexDocument(new DocumentRecord(1L, "Java Concurrency Guide", "Locks and threads", Instant.now()));
        engine.indexDocument(new DocumentRecord(2L, "Spring Boot Basics", "Concurrency patterns in Spring", Instant.now()));

        // Direct multi-word title phrase match
        assertThat(engine.suggest("java con", 5)).containsExactly("java concurrency guide");

        // Multi-word fallback: no title starts with "spring boot con", so autocomplete last token "con"
        assertThat(engine.suggest("spring boot con", 5)).containsExactly("spring boot concurrency");
    }

    @Test
    void enforcesIdempotencyClearAndEdgeCaseGuards() {
        DocumentRecord doc = new DocumentRecord(10L, "Redis Streams", "Durable event bus", Instant.now());
        engine.indexDocument(doc);
        int initialCount = engine.getIndexedTermCount();
        engine.indexDocument(doc); // duplicate ID should be ignored

        assertThat(engine.getIndexedTermCount()).isEqualTo(initialCount);
        assertThat(engine.suggest("xyz", 5)).isEmpty();
        assertThat(engine.suggest("   ", 5)).isEmpty();
        assertThat(engine.suggest("...", 5)).isEmpty();
        assertThat(engine.suggest("red", 0)).isEmpty();

        engine.clear();
        assertThat(engine.getIndexedTermCount()).isZero();
        assertThat(engine.suggest("red", 5)).isEmpty();

        assertThatThrownBy(() -> engine.indexDocument(new DocumentRecord(null, "No ID", "Body", Instant.now())))
                .isInstanceOf(IllegalArgumentException.class);
    }
}

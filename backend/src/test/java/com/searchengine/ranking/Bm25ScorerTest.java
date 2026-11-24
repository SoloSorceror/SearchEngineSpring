package com.searchengine.ranking;

import static org.assertj.core.api.Assertions.assertThat;

import com.searchengine.analysis.StandardTextAnalyzer;
import com.searchengine.analysis.TextAnalyzer;
import com.searchengine.domain.DocumentRecord;
import com.searchengine.index.InMemoryInvertedIndex;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class Bm25ScorerTest {

    private TextAnalyzer analyzer;
    private InMemoryInvertedIndex index;
    private Bm25Scorer scorer;

    @BeforeEach
    void setUp() {
        analyzer = StandardTextAnalyzer.defaultAnalyzer();
        index = new InMemoryInvertedIndex(analyzer);
        scorer = new Bm25Scorer();
    }

    @Test
    void titleMatchOutranksBodyOnlyMatch() {
        index.indexDocument(new DocumentRecord(1L, "Java Concurrency", "Threads and locks", Instant.now()));
        index.indexDocument(new DocumentRecord(2L, "Backend Notes", "Java concurrency with locks", Instant.now()));

        List<String> terms = analyzer.analyze("java concurrency");
        double titleHitScore = scorer.score(1L, terms, index);
        double bodyOnlyScore = scorer.score(2L, terms, index);

        assertThat(titleHitScore).isGreaterThan(bodyOnlyScore);
    }

    @Test
    void rareTermsContributeHigherIdfScoreThanCommonTerms() {
        index.indexDocument(new DocumentRecord(1L, "Guide", "java database tuning", Instant.now()));
        index.indexDocument(new DocumentRecord(2L, "Guide", "java redis caching", Instant.now()));
        index.indexDocument(new DocumentRecord(3L, "Guide", "java kafka streaming", Instant.now()));

        double commonTermScore = scorer.score(2L, analyzer.analyze("java"), index);
        double rareTermScore = scorer.score(2L, analyzer.analyze("redis"), index);

        assertThat(rareTermScore).isGreaterThan(commonTermScore);
    }

    @Test
    void shorterFocusedDocumentOutranksLongDilutedDocument() {
        index.indexDocument(new DocumentRecord(1L, "Notes", "bm25 ranking", Instant.now()));
        index.indexDocument(new DocumentRecord(
                2L,
                "Notes",
                "bm25 ranking alpha beta gamma delta epsilon zeta eta theta iota kappa lambda mu nu xi",
                Instant.now()
        ));

        List<String> terms = analyzer.analyze("bm25");
        double shortDocScore = scorer.score(1L, terms, index);
        double longDocScore = scorer.score(2L, terms, index);

        assertThat(shortDocScore).isGreaterThan(longDocScore);
    }

    @Test
    void duplicateQueryTermsDoNotInflateScoreAndEmptyCorpusIsSafe() {
        assertThat(scorer.score(1L, List.of("java"), index)).isZero();

        index.indexDocument(new DocumentRecord(1L, "Java Guide", "Java streams and locks", Instant.now()));
        double singleScore = scorer.score(1L, List.of("java"), index);
        double repeatedScore = scorer.score(1L, List.of("java", "java", "java"), index);
        double unmatchedScore = scorer.score(1L, List.of("nonexistent"), index);

        assertThat(repeatedScore).isEqualTo(singleScore);
        assertThat(unmatchedScore).isZero();
        assertThat(Double.isNaN(singleScore)).isFalse();
        assertThat(Double.isInfinite(singleScore)).isFalse();
    }
}

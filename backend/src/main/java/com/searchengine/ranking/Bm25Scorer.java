package com.searchengine.ranking;

import com.searchengine.index.SearchField;
import com.searchengine.index.SearchIndexReader;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Field-weighted Okapi BM25 scorer combining title and body relevance scores.
 */
public class Bm25Scorer implements ScoringStrategy {

    public static final double DEFAULT_K1 = 1.5;
    public static final double DEFAULT_B = 0.75;
    public static final double DEFAULT_TITLE_BOOST = 2.5;
    public static final double DEFAULT_BODY_BOOST = 1.0;

    private final double k1;
    private final double b;
    private final double titleBoost;
    private final double bodyBoost;

    public Bm25Scorer() {
        this(DEFAULT_K1, DEFAULT_B, DEFAULT_TITLE_BOOST, DEFAULT_BODY_BOOST);
    }

    public Bm25Scorer(double k1, double b, double titleBoost, double bodyBoost) {
        if (k1 < 0.0) {
            throw new IllegalArgumentException("k1 must be non-negative");
        }
        if (b < 0.0 || b > 1.0) {
            throw new IllegalArgumentException("b must be between 0.0 and 1.0");
        }
        if (titleBoost < 0.0 || bodyBoost < 0.0) {
            throw new IllegalArgumentException("Field boosts must be non-negative");
        }
        this.k1 = k1;
        this.b = b;
        this.titleBoost = titleBoost;
        this.bodyBoost = bodyBoost;
    }

    @Override
    public double score(Long docId, List<String> queryTerms, SearchIndexReader reader) {
        Objects.requireNonNull(reader, "reader must not be null");
        if (docId == null || queryTerms == null || queryTerms.isEmpty() || reader.getDocumentCount() == 0) {
            return 0.0;
        }

        Set<String> uniqueTerms = deduplicate(queryTerms);
        if (uniqueTerms.isEmpty()) {
            return 0.0;
        }

        double titleScore = titleBoost > 0.0 ? scoreField(SearchField.TITLE, docId, uniqueTerms, reader) : 0.0;
        double bodyScore = bodyBoost > 0.0 ? scoreField(SearchField.BODY, docId, uniqueTerms, reader) : 0.0;
        return (titleBoost * titleScore) + (bodyBoost * bodyScore);
    }

    private double scoreField(SearchField field, Long docId, Set<String> terms, SearchIndexReader reader) {
        int totalDocs = reader.getDocumentCount();
        double avgDocLen = reader.getAverageDocumentLength(field);
        if (totalDocs == 0 || avgDocLen <= 0.0) {
            return 0.0;
        }

        int docLen = reader.getDocumentLength(field, docId);
        double fieldScore = 0.0;

        for (String term : terms) {
            int tf = reader.getTermFrequency(field, term, docId);
            int df = reader.getDocumentFrequency(field, term);
            if (tf <= 0 || df <= 0) {
                continue;
            }

            double idf = Math.log(((totalDocs - df + 0.5) / (df + 0.5)) + 1.0);
            double lengthNorm = 1.0 - b + b * (docLen / avgDocLen);
            double tfComponent = (tf * (k1 + 1.0)) / (tf + k1 * lengthNorm);
            fieldScore += idf * tfComponent;
        }
        return fieldScore;
    }

    private Set<String> deduplicate(List<String> queryTerms) {
        Set<String> unique = new LinkedHashSet<>();
        for (String term : queryTerms) {
            if (term != null && !term.isBlank()) {
                unique.add(term);
            }
        }
        return unique;
    }
}

package com.searchengine.ranking;

import com.searchengine.index.SearchIndexReader;
import java.util.List;

/**
 * Strategy contract for scoring a candidate document against analyzed query terms.
 */
public interface ScoringStrategy {

    /**
     * Computes a relevance score for {@code docId}; non-matching documents score {@code 0.0}.
     */
    double score(Long docId, List<String> queryTerms, SearchIndexReader reader);
}

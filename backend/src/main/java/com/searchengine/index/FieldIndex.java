package com.searchengine.index;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Package-private postings and length tracker for a single {@link SearchField}.
 */
final class FieldIndex {

    private final Map<String, Map<Long, Integer>> postings = new HashMap<>();
    private final Map<Long, Integer> docLengths = new HashMap<>();
    private long totalTokenCount = 0L;

    void indexDocument(long docId, List<String> tokens) {
        docLengths.put(docId, tokens.size());
        totalTokenCount += tokens.size();

        for (String token : tokens) {
            postings.computeIfAbsent(token, k -> new HashMap<>())
                    .merge(docId, 1, Integer::sum);
        }
    }

    Set<Long> getMatchingDocIds(String term) {
        Map<Long, Integer> termPostings = postings.get(term);
        return termPostings == null ? Set.of() : Set.copyOf(termPostings.keySet());
    }

    /**
     * Returns an uncopied view of matching document IDs; callers must hold the index read lock.
     */
    Set<Long> rawMatchingDocIds(String term) {
        Map<Long, Integer> termPostings = postings.get(term);
        return termPostings == null ? Set.of() : termPostings.keySet();
    }

    int getTermFrequency(String term, long docId) {
        Map<Long, Integer> termPostings = postings.get(term);
        return termPostings == null ? 0 : termPostings.getOrDefault(docId, 0);
    }

    int getDocumentFrequency(String term) {
        Map<Long, Integer> termPostings = postings.get(term);
        return termPostings == null ? 0 : termPostings.size();
    }

    int getDocumentLength(long docId) {
        return docLengths.getOrDefault(docId, 0);
    }

    double getAverageDocumentLength() {
        return docLengths.isEmpty() ? 0.0 : (double) totalTokenCount / docLengths.size();
    }

    void clear() {
        postings.clear();
        docLengths.clear();
        totalTokenCount = 0L;
    }
}

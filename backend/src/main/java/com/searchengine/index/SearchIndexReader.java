package com.searchengine.index;

import com.searchengine.domain.DocumentRecord;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * Read-only contract for querying the inverted index and corpus statistics (ISP).
 */
public interface SearchIndexReader {

    /**
     * Executes {@code action} under a single consistent read-lock snapshot of the index.
     */
    <T> T withReadLock(Function<SearchIndexReader, T> action);

    /**
     * Returns candidate document IDs matching at least one analyzed query term in any field.
     */
    Set<Long> findCandidateDocIds(List<String> queryTerms);

    /**
     * Retrieves the indexed document record by ID if present.
     */
    Optional<DocumentRecord> getDocument(Long docId);

    /**
     * Returns total number of indexed documents in the corpus.
     */
    int getDocumentCount();

    /**
     * Returns term frequency of {@code term} within {@code field} of document {@code docId}.
     */
    int getTermFrequency(SearchField field, String term, Long docId);

    /**
     * Returns number of documents containing {@code term} in {@code field}.
     */
    int getDocumentFrequency(SearchField field, String term);

    /**
     * Returns analyzed token count of {@code docId} in {@code field}.
     */
    int getDocumentLength(SearchField field, Long docId);

    /**
     * Returns average token length across all indexed documents for {@code field}.
     */
    double getAverageDocumentLength(SearchField field);
}

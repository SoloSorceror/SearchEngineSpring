package com.searchengine.autocomplete;

import com.searchengine.domain.DocumentRecord;
import java.util.List;

/**
 * Pure-Java contract for prefix-based autocomplete indexing and Top-K suggestion retrieval.
 */
public interface AutocompleteEngine {

    /**
     * Indexes a single document idempotently (no-op if its ID was already indexed).
     */
    void indexDocument(DocumentRecord document);

    /**
     * Indexes a batch of documents.
     */
    void indexAll(List<DocumentRecord> documents);

    /**
     * Returns up to {@code limit} ranked autocomplete suggestions for the given prefix.
     */
    List<String> suggest(String prefix, int limit);

    /**
     * Clears all indexed terms and resets internal state.
     */
    void clear();

    /**
     * Returns the number of unique terms and title phrases stored in the engine.
     */
    int getIndexedTermCount();
}

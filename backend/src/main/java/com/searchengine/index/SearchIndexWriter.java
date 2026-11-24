package com.searchengine.index;

import com.searchengine.domain.DocumentRecord;
import java.util.List;

/**
 * Write-only contract for mutating the inverted index (ISP).
 */
public interface SearchIndexWriter {

    /**
     * Indexes a single document idempotently (no-op if its ID is already indexed).
     */
    void indexDocument(DocumentRecord document);

    /**
     * Indexes a batch of documents.
     */
    void indexAll(List<DocumentRecord> documents);

    /**
     * Clears all indexed documents, postings, and corpus statistics.
     */
    void clear();
}

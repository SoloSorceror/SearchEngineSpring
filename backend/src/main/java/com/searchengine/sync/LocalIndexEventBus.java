package com.searchengine.sync;

import com.searchengine.domain.DocumentRecord;
import com.searchengine.index.SearchIndexWriter;
import java.util.Objects;

/**
 * Single-node local implementation of {@link IndexEventBus} updating the in-memory index synchronously.
 */
public class LocalIndexEventBus implements IndexEventBus {

    private final SearchIndexWriter indexWriter;

    public LocalIndexEventBus(SearchIndexWriter indexWriter) {
        this.indexWriter = Objects.requireNonNull(indexWriter, "indexWriter must not be null");
    }

    @Override
    public void publishDocumentAdded(DocumentRecord document) {
        indexWriter.indexDocument(document);
    }
}

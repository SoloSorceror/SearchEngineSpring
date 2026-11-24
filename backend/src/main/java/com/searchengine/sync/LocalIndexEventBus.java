package com.searchengine.sync;

import com.searchengine.autocomplete.AutocompleteEngine;
import com.searchengine.domain.DocumentRecord;
import com.searchengine.index.SearchIndexWriter;
import java.util.Objects;

/**
 * Single-node local implementation of {@link IndexEventBus} updating the index and Trie synchronously.
 */
public class LocalIndexEventBus implements IndexEventBus {

    private final SearchIndexWriter indexWriter;
    private final AutocompleteEngine autocompleteEngine;

    public LocalIndexEventBus(SearchIndexWriter indexWriter, AutocompleteEngine autocompleteEngine) {
        this.indexWriter = Objects.requireNonNull(indexWriter, "indexWriter must not be null");
        this.autocompleteEngine = Objects.requireNonNull(autocompleteEngine, "autocompleteEngine must not be null");
    }

    @Override
    public void publishDocumentAdded(DocumentRecord document) {
        indexWriter.indexDocument(document);
        autocompleteEngine.indexDocument(document);
    }
}

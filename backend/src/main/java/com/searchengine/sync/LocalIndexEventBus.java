package com.searchengine.sync;

import com.searchengine.autocomplete.AutocompleteEngine;
import com.searchengine.cache.SearchCache;
import com.searchengine.domain.DocumentRecord;
import com.searchengine.index.SearchIndexWriter;
import com.searchengine.service.CachedSearchResult;
import java.util.List;
import java.util.Objects;

/**
 * Single-node local implementation of {@link IndexEventBus} updating the index, Trie, and L1 caches.
 */
public class LocalIndexEventBus implements IndexEventBus {

    private final SearchIndexWriter indexWriter;
    private final AutocompleteEngine autocompleteEngine;
    private final SearchCache<String, CachedSearchResult> searchResultCache;
    private final SearchCache<String, List<String>> autocompleteCache;

    public LocalIndexEventBus(
            SearchIndexWriter indexWriter,
            AutocompleteEngine autocompleteEngine,
            SearchCache<String, CachedSearchResult> searchResultCache,
            SearchCache<String, List<String>> autocompleteCache
    ) {
        this.indexWriter = Objects.requireNonNull(indexWriter, "indexWriter must not be null");
        this.autocompleteEngine = Objects.requireNonNull(autocompleteEngine, "autocompleteEngine must not be null");
        this.searchResultCache = Objects.requireNonNull(searchResultCache, "searchResultCache must not be null");
        this.autocompleteCache = Objects.requireNonNull(autocompleteCache, "autocompleteCache must not be null");
    }

    @Override
    public void publishDocumentAdded(DocumentRecord document) {
        indexWriter.indexDocument(document);
        autocompleteEngine.indexDocument(document);
        searchResultCache.clear();
        autocompleteCache.clear();
    }
}

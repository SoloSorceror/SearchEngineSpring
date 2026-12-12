package com.searchengine.sync;

import com.searchengine.autocomplete.AutocompleteEngine;
import com.searchengine.cache.TwoTierCacheManager;
import com.searchengine.domain.DocumentRecord;
import com.searchengine.index.SearchIndexWriter;
import com.searchengine.service.CachedSearchResult;
import java.util.List;
import java.util.Objects;

/**
 * Single-node local implementation of {@link IndexEventBus} updating the index, Trie, and local L1 caches.
 */
public class LocalIndexEventBus implements IndexEventBus {

    private final SearchIndexWriter indexWriter;
    private final AutocompleteEngine autocompleteEngine;
    private final TwoTierCacheManager<String, CachedSearchResult> searchCacheManager;
    private final TwoTierCacheManager<String, List<String>> autocompleteCacheManager;
    private final IndexVersionTracker versionTracker;

    public LocalIndexEventBus(
            SearchIndexWriter indexWriter,
            AutocompleteEngine autocompleteEngine,
            TwoTierCacheManager<String, CachedSearchResult> searchCacheManager,
            TwoTierCacheManager<String, List<String>> autocompleteCacheManager,
            IndexVersionTracker versionTracker
    ) {
        this.indexWriter = Objects.requireNonNull(indexWriter, "indexWriter must not be null");
        this.autocompleteEngine = Objects.requireNonNull(autocompleteEngine, "autocompleteEngine must not be null");
        this.searchCacheManager = Objects.requireNonNull(searchCacheManager, "searchCacheManager must not be null");
        this.autocompleteCacheManager = Objects.requireNonNull(autocompleteCacheManager, "autocompleteCacheManager must not be null");
        this.versionTracker = Objects.requireNonNull(versionTracker, "versionTracker must not be null");
    }

    @Override
    public void publishDocumentAdded(DocumentRecord document) {
        indexWriter.indexDocument(document);
        autocompleteEngine.indexDocument(document);
        versionTracker.incrementVersion();
        searchCacheManager.invalidateLocal();
        autocompleteCacheManager.invalidateLocal();
    }
}

package com.searchengine.sync;

import com.searchengine.autocomplete.AutocompleteEngine;
import com.searchengine.cache.TwoTierCacheManager;
import com.searchengine.domain.DocumentRecord;
import com.searchengine.index.SearchIndexWriter;
import com.searchengine.service.CachedSearchResult;
import com.searchengine.service.DocumentService;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Rebuilds the in-memory search index and autocomplete Trie from PostgreSQL on application startup.
 */
@Component
public class StartupIndexLoader {

    private static final Logger log = LoggerFactory.getLogger(StartupIndexLoader.class);

    private final DocumentService documentService;
    private final SearchIndexWriter searchIndexWriter;
    private final AutocompleteEngine autocompleteEngine;
    private final TwoTierCacheManager<String, CachedSearchResult> searchCacheManager;
    private final TwoTierCacheManager<String, List<String>> autocompleteCacheManager;
    private final IndexVersionTracker indexVersionTracker;

    private volatile boolean ready = false;

    public StartupIndexLoader(
            DocumentService documentService,
            SearchIndexWriter searchIndexWriter,
            AutocompleteEngine autocompleteEngine,
            @Qualifier("searchCacheManager") TwoTierCacheManager<String, CachedSearchResult> searchCacheManager,
            @Qualifier("autocompleteCacheManager") TwoTierCacheManager<String, List<String>> autocompleteCacheManager,
            IndexVersionTracker indexVersionTracker
    ) {
        this.documentService = documentService;
        this.searchIndexWriter = searchIndexWriter;
        this.autocompleteEngine = autocompleteEngine;
        this.searchCacheManager = searchCacheManager;
        this.autocompleteCacheManager = autocompleteCacheManager;
        this.indexVersionTracker = indexVersionTracker;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        rebuildIndex();
    }

    /**
     * Clears and reloads all persisted documents from the source-of-truth database into memory.
     */
    public void rebuildIndex() {
        long startNanos = System.nanoTime();
        List<DocumentRecord> documents = documentService.getAllDocuments();
        searchIndexWriter.clear();
        autocompleteEngine.clear();
        searchCacheManager.invalidateLocal();
        autocompleteCacheManager.invalidateLocal();
        searchIndexWriter.indexAll(documents);
        autocompleteEngine.indexAll(documents);
        indexVersionTracker.syncFromSource();
        this.ready = true;
        double elapsedMs = (System.nanoTime() - startNanos) / 1_000_000.0;
        log.info("Startup index rebuild completed: {} documents, {} autocomplete terms indexed at v{} in {} ms",
                documents.size(), autocompleteEngine.getIndexedTermCount(),
                indexVersionTracker.currentVersion(), String.format("%.2f", elapsedMs));
    }

    public boolean isReady() {
        return ready;
    }
}

package com.searchengine.sync;

import com.searchengine.autocomplete.AutocompleteEngine;
import com.searchengine.cache.SearchCache;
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
    private final SearchCache<String, CachedSearchResult> searchResultCache;
    private final SearchCache<String, List<String>> autocompleteCache;

    private volatile boolean ready = false;

    public StartupIndexLoader(
            DocumentService documentService,
            SearchIndexWriter searchIndexWriter,
            AutocompleteEngine autocompleteEngine,
            @Qualifier("searchResultCache") SearchCache<String, CachedSearchResult> searchResultCache,
            @Qualifier("autocompleteCache") SearchCache<String, List<String>> autocompleteCache
    ) {
        this.documentService = documentService;
        this.searchIndexWriter = searchIndexWriter;
        this.autocompleteEngine = autocompleteEngine;
        this.searchResultCache = searchResultCache;
        this.autocompleteCache = autocompleteCache;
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
        searchResultCache.clear();
        autocompleteCache.clear();
        searchIndexWriter.indexAll(documents);
        autocompleteEngine.indexAll(documents);
        this.ready = true;
        double elapsedMs = (System.nanoTime() - startNanos) / 1_000_000.0;
        log.info("Startup index rebuild completed: {} documents, {} autocomplete terms indexed in {} ms",
                documents.size(), autocompleteEngine.getIndexedTermCount(), String.format("%.2f", elapsedMs));
    }

    public boolean isReady() {
        return ready;
    }
}

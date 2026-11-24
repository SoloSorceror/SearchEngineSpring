package com.searchengine.sync;

import com.searchengine.domain.DocumentRecord;
import com.searchengine.index.SearchIndexWriter;
import com.searchengine.service.DocumentService;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Rebuilds the in-memory search structures from PostgreSQL on application startup.
 */
@Component
public class StartupIndexLoader {

    private static final Logger log = LoggerFactory.getLogger(StartupIndexLoader.class);

    private final DocumentService documentService;
    private final SearchIndexWriter searchIndexWriter;

    public StartupIndexLoader(DocumentService documentService, SearchIndexWriter searchIndexWriter) {
        this.documentService = documentService;
        this.searchIndexWriter = searchIndexWriter;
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
        searchIndexWriter.indexAll(documents);
        double elapsedMs = (System.nanoTime() - startNanos) / 1_000_000.0;
        log.info("Startup index rebuild completed: {} documents indexed in {} ms",
                documents.size(), String.format("%.2f", elapsedMs));
    }
}

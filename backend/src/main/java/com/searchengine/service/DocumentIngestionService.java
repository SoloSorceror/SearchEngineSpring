package com.searchengine.service;

import com.searchengine.domain.DocumentRecord;
import com.searchengine.sync.IndexEventBus;
import org.springframework.stereotype.Service;

/**
 * Coordinates durable persistence first and index event publication second.
 */
@Service
public class DocumentIngestionService {

    private final DocumentService documentService;
    private final IndexEventBus indexEventBus;

    public DocumentIngestionService(DocumentService documentService, IndexEventBus indexEventBus) {
        this.documentService = documentService;
        this.indexEventBus = indexEventBus;
    }

    /**
     * Saves the document in PostgreSQL (committing the DB transaction before returning),
     * then notifies the {@link IndexEventBus} so in-memory indexes never observe uncommitted writes.
     */
    public DocumentRecord ingestDocument(String title, String information) {
        DocumentRecord saved = documentService.createDocument(title, information);
        indexEventBus.publishDocumentAdded(saved);
        return saved;
    }
}

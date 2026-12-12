package com.searchengine.api.controller;

import com.searchengine.api.dto.CreateDocumentRequest;
import com.searchengine.api.dto.DocumentListResponse;
import com.searchengine.api.dto.DocumentResponse;
import com.searchengine.api.dto.ResponseMeta;
import com.searchengine.config.InstanceProperties;
import com.searchengine.domain.DocumentRecord;
import com.searchengine.service.DocumentIngestionService;
import com.searchengine.service.DocumentService;
import com.searchengine.sync.IndexVersionTracker;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for uploading and retrieving persisted documents.
 */
@RestController
@RequestMapping("/api/docs")
public class DocumentController {

    private static final String CACHE_NONE = "NONE";

    private final DocumentIngestionService ingestionService;
    private final DocumentService documentService;
    private final InstanceProperties instanceProperties;
    private final IndexVersionTracker indexVersionTracker;

    public DocumentController(
            DocumentIngestionService ingestionService,
            DocumentService documentService,
            InstanceProperties instanceProperties,
            IndexVersionTracker indexVersionTracker
    ) {
        this.ingestionService = ingestionService;
        this.documentService = documentService;
        this.instanceProperties = instanceProperties;
        this.indexVersionTracker = indexVersionTracker;
    }

    @PostMapping
    public ResponseEntity<DocumentResponse> createDocument(@Valid @RequestBody CreateDocumentRequest request) {
        long startNanos = System.nanoTime();
        DocumentRecord created = ingestionService.ingestDocument(request.title(), request.information());
        return ResponseEntity.status(HttpStatus.CREATED).body(DocumentResponse.from(created, buildMeta(startNanos)));
    }

    @GetMapping
    public ResponseEntity<DocumentListResponse> getAllDocuments() {
        long startNanos = System.nanoTime();
        List<DocumentRecord> documents = documentService.getAllDocuments();
        return ResponseEntity.ok(new DocumentListResponse(documents.size(), documents, buildMeta(startNanos)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<DocumentResponse> getDocumentById(@PathVariable Long id) {
        long startNanos = System.nanoTime();
        DocumentRecord document = documentService.getDocumentById(id);
        return ResponseEntity.ok(DocumentResponse.from(document, buildMeta(startNanos)));
    }

    private ResponseMeta buildMeta(long startNanos) {
        return ResponseMeta.of(
                instanceProperties.instanceId(),
                CACHE_NONE,
                indexVersionTracker.currentVersion(),
                startNanos
        );
    }
}

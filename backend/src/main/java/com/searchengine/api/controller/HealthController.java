package com.searchengine.api.controller;

import com.searchengine.api.dto.HealthResponse;
import com.searchengine.config.InstanceProperties;
import com.searchengine.index.SearchIndexReader;
import com.searchengine.service.DocumentService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Health endpoint exposing instance identity and corpus readiness for Nginx and diagnostics.
 */
@RestController
@RequestMapping("/api/health")
public class HealthController {

    private static final long INITIAL_INDEX_VERSION = 0L;

    private final DocumentService documentService;
    private final SearchIndexReader searchIndexReader;
    private final InstanceProperties instanceProperties;

    public HealthController(
            DocumentService documentService,
            SearchIndexReader searchIndexReader,
            InstanceProperties instanceProperties
    ) {
        this.documentService = documentService;
        this.searchIndexReader = searchIndexReader;
        this.instanceProperties = instanceProperties;
    }

    @GetMapping
    public ResponseEntity<HealthResponse> health() {
        HealthResponse response = new HealthResponse(
                "UP",
                instanceProperties.instanceId(),
                documentService.countDocuments(),
                searchIndexReader.getDocumentCount(),
                INITIAL_INDEX_VERSION
        );
        return ResponseEntity.ok(response);
    }
}

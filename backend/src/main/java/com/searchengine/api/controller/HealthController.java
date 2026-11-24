package com.searchengine.api.controller;

import com.searchengine.api.dto.HealthResponse;
import com.searchengine.config.InstanceProperties;
import com.searchengine.index.SearchIndexReader;
import com.searchengine.service.DocumentService;
import com.searchengine.sync.StartupIndexLoader;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Health and readiness endpoint exposing instance identity and corpus readiness for Nginx and diagnostics.
 */
@RestController
@RequestMapping("/api/health")
public class HealthController {

    private static final long INITIAL_INDEX_VERSION = 0L;

    private final DocumentService documentService;
    private final SearchIndexReader searchIndexReader;
    private final StartupIndexLoader startupIndexLoader;
    private final InstanceProperties instanceProperties;

    public HealthController(
            DocumentService documentService,
            SearchIndexReader searchIndexReader,
            StartupIndexLoader startupIndexLoader,
            InstanceProperties instanceProperties
    ) {
        this.documentService = documentService;
        this.searchIndexReader = searchIndexReader;
        this.startupIndexLoader = startupIndexLoader;
        this.instanceProperties = instanceProperties;
    }

    @GetMapping
    public ResponseEntity<HealthResponse> health() {
        boolean ready = startupIndexLoader.isReady();
        HealthResponse response = new HealthResponse(
                ready ? "UP" : "STARTING",
                instanceProperties.instanceId(),
                documentService.countDocuments(),
                searchIndexReader.getDocumentCount(),
                INITIAL_INDEX_VERSION
        );
        HttpStatus status = ready ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE;
        return ResponseEntity.status(status).body(response);
    }
}

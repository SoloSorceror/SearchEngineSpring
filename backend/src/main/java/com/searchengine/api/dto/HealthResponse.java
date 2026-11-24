package com.searchengine.api.dto;

/**
 * Health and readiness status payload used by load balancers and diagnostics.
 */
public record HealthResponse(
        String status,
        String servedBy,
        long documentCount,
        int indexedDocumentCount,
        long indexVersion
) {
}

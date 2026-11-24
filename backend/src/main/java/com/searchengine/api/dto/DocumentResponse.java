package com.searchengine.api.dto;

import com.searchengine.domain.DocumentRecord;
import java.time.Instant;

/**
 * API response representing a single document alongside execution telemetry.
 */
public record DocumentResponse(
        Long id,
        String title,
        String information,
        Instant createdAt,
        ResponseMeta meta
) {

    public static DocumentResponse from(DocumentRecord doc, ResponseMeta meta) {
        return new DocumentResponse(doc.id(), doc.title(), doc.information(), doc.createdAt(), meta);
    }
}

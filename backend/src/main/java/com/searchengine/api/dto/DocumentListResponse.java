package com.searchengine.api.dto;

import com.searchengine.domain.DocumentRecord;
import java.util.List;

/**
 * API response wrapping a list of persisted documents with execution telemetry.
 */
public record DocumentListResponse(
        int count,
        List<DocumentRecord> documents,
        ResponseMeta meta
) {
}

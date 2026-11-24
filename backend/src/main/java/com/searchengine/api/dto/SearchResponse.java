package com.searchengine.api.dto;

import java.util.List;

/**
 * Full-text search response containing ranked hits and node telemetry.
 */
public record SearchResponse(
        String query,
        int totalHits,
        List<SearchResultItem> results,
        ResponseMeta meta
) {
}

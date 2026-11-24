package com.searchengine.service;

import com.searchengine.api.dto.SearchResultItem;
import java.util.List;

/**
 * Immutable cached payload for full-text search results.
 */
public record CachedSearchResult(
        int totalHits,
        List<SearchResultItem> results
) {

    public CachedSearchResult {
        results = results == null ? List.of() : List.copyOf(results);
    }
}

package com.searchengine.service;

import com.searchengine.api.dto.SearchResultItem;
import com.searchengine.cache.CacheStatus;
import java.util.List;

/**
 * Domain result of executing a search query prior to HTTP envelope wrapping.
 */
public record SearchExecutionResult(
        int totalHits,
        List<SearchResultItem> results,
        CacheStatus cacheStatus,
        long indexVersion
) {

    public SearchExecutionResult {
        results = results == null ? List.of() : List.copyOf(results);
    }
}

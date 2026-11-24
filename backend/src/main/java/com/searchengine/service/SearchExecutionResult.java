package com.searchengine.service;

import com.searchengine.api.dto.SearchResultItem;
import java.util.List;

/**
 * Domain result of executing a search query prior to HTTP envelope wrapping.
 */
public record SearchExecutionResult(
        int totalHits,
        List<SearchResultItem> results
) {
}

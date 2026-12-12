package com.searchengine.service;

import com.searchengine.cache.CacheStatus;
import java.util.List;

/**
 * Domain result of executing an autocomplete query alongside cache hit telemetry.
 */
public record AutocompleteExecutionResult(
        List<String> suggestions,
        CacheStatus cacheStatus,
        long indexVersion
) {

    public AutocompleteExecutionResult {
        suggestions = suggestions == null ? List.of() : List.copyOf(suggestions);
    }
}

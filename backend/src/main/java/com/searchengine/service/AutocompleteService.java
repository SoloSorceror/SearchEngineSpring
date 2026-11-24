package com.searchengine.service;

/**
 * Application contract for prefix autocomplete suggestions.
 */
public interface AutocompleteService {

    /**
     * Returns up to {@code limit} ranked suggestions for {@code prefix} with cache telemetry.
     */
    AutocompleteExecutionResult suggest(String prefix, int limit);
}

package com.searchengine.service;

/**
 * Application contract for full-text search execution.
 */
public interface SearchService {

    /**
     * Executes a full-text search query and returns up to {@code limit} ranked results.
     */
    SearchExecutionResult search(String query, int limit);
}

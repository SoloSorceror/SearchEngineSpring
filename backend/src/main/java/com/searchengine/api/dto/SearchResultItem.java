package com.searchengine.api.dto;

/**
 * Single ranked document hit returned by {@code GET /api/search}.
 */
public record SearchResultItem(
        Long id,
        String title,
        String snippet,
        double score
) {
}

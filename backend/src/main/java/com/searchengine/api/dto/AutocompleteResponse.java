package com.searchengine.api.dto;

import java.util.List;

/**
 * API response payload for prefix autocomplete suggestions.
 */
public record AutocompleteResponse(
        String prefix,
        List<String> suggestions,
        ResponseMeta meta
) {
}

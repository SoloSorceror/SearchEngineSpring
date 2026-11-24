package com.searchengine.service;

import java.util.List;

/**
 * Application contract for prefix autocomplete suggestions.
 */
public interface AutocompleteService {

    /**
     * Returns up to {@code limit} ranked suggestions for {@code prefix}.
     */
    List<String> suggest(String prefix, int limit);
}

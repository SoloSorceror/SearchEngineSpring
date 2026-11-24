package com.searchengine.service;

import com.searchengine.autocomplete.AutocompleteEngine;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Default implementation of {@link AutocompleteService} backed by {@link AutocompleteEngine}.
 */
@Service
public class DefaultAutocompleteService implements AutocompleteService {

    private final AutocompleteEngine autocompleteEngine;

    public DefaultAutocompleteService(AutocompleteEngine autocompleteEngine) {
        this.autocompleteEngine = autocompleteEngine;
    }

    @Override
    public List<String> suggest(String prefix, int limit) {
        if (prefix == null || prefix.isBlank() || limit <= 0) {
            return List.of();
        }
        return autocompleteEngine.suggest(prefix, limit);
    }
}

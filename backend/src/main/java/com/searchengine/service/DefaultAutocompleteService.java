package com.searchengine.service;

import com.searchengine.autocomplete.AutocompleteEngine;
import com.searchengine.cache.CacheKeyBuilder;
import com.searchengine.cache.CacheStatus;
import com.searchengine.cache.SearchCache;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

/**
 * Default implementation of {@link AutocompleteService} backed by L1 cache and {@link AutocompleteEngine}.
 */
@Service
public class DefaultAutocompleteService implements AutocompleteService {

    private static final long INITIAL_INDEX_VERSION = 0L;

    private final AutocompleteEngine autocompleteEngine;
    private final SearchCache<String, List<String>> autocompleteCache;

    public DefaultAutocompleteService(
            AutocompleteEngine autocompleteEngine,
            @Qualifier("autocompleteCache") SearchCache<String, List<String>> autocompleteCache
    ) {
        this.autocompleteEngine = autocompleteEngine;
        this.autocompleteCache = autocompleteCache;
    }

    @Override
    public AutocompleteExecutionResult suggest(String prefix, int limit) {
        if (prefix == null || prefix.isBlank() || limit <= 0) {
            return new AutocompleteExecutionResult(List.of(), CacheStatus.NONE);
        }

        String cacheKey = CacheKeyBuilder.autocompleteKey(INITIAL_INDEX_VERSION, prefix, limit);
        Optional<List<String>> cached = autocompleteCache.get(cacheKey);
        if (cached.isPresent()) {
            return new AutocompleteExecutionResult(cached.get(), CacheStatus.L1_HIT);
        }

        List<String> suggestions = List.copyOf(autocompleteEngine.suggest(prefix, limit));
        autocompleteCache.put(cacheKey, suggestions);
        return new AutocompleteExecutionResult(suggestions, CacheStatus.MISS);
    }
}

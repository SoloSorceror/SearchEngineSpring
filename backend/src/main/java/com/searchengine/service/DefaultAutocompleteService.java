package com.searchengine.service;

import com.searchengine.autocomplete.AutocompleteEngine;
import com.searchengine.cache.CacheKeyBuilder;
import com.searchengine.cache.CacheLookupResult;
import com.searchengine.cache.CacheStatus;
import com.searchengine.cache.TwoTierCacheManager;
import java.util.List;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

/**
 * Default implementation of {@link AutocompleteService} backed by two-tier caching and {@link AutocompleteEngine}.
 */
@Service
public class DefaultAutocompleteService implements AutocompleteService {

    private static final long INITIAL_INDEX_VERSION = 0L;

    private final AutocompleteEngine autocompleteEngine;
    private final TwoTierCacheManager<String, List<String>> autocompleteCacheManager;

    public DefaultAutocompleteService(
            AutocompleteEngine autocompleteEngine,
            @Qualifier("autocompleteCacheManager") TwoTierCacheManager<String, List<String>> autocompleteCacheManager
    ) {
        this.autocompleteEngine = autocompleteEngine;
        this.autocompleteCacheManager = autocompleteCacheManager;
    }

    @Override
    public AutocompleteExecutionResult suggest(String prefix, int limit) {
        if (prefix == null || prefix.isBlank() || limit <= 0) {
            return new AutocompleteExecutionResult(List.of(), CacheStatus.NONE);
        }

        String cacheKey = CacheKeyBuilder.autocompleteKey(INITIAL_INDEX_VERSION, prefix, limit);
        CacheLookupResult<List<String>> lookup = autocompleteCacheManager.get(cacheKey);
        if (lookup.value().isPresent()) {
            return new AutocompleteExecutionResult(lookup.value().get(), lookup.status());
        }

        List<String> suggestions = List.copyOf(autocompleteEngine.suggest(prefix, limit));
        autocompleteCacheManager.put(cacheKey, suggestions);
        return new AutocompleteExecutionResult(suggestions, CacheStatus.MISS);
    }
}

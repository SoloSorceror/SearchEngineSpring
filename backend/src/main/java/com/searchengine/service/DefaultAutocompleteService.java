package com.searchengine.service;

import com.searchengine.autocomplete.AutocompleteEngine;
import com.searchengine.cache.CacheKeyBuilder;
import com.searchengine.cache.CacheLookupResult;
import com.searchengine.cache.CacheStatus;
import com.searchengine.cache.TwoTierCacheManager;
import com.searchengine.sync.IndexVersionTracker;
import java.util.List;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

/**
 * Default implementation of {@link AutocompleteService} backed by two-tier caching and {@link AutocompleteEngine}.
 */
@Service
public class DefaultAutocompleteService implements AutocompleteService {

    private final AutocompleteEngine autocompleteEngine;
    private final TwoTierCacheManager<String, List<String>> autocompleteCacheManager;
    private final IndexVersionTracker indexVersionTracker;

    public DefaultAutocompleteService(
            AutocompleteEngine autocompleteEngine,
            @Qualifier("autocompleteCacheManager") TwoTierCacheManager<String, List<String>> autocompleteCacheManager,
            IndexVersionTracker indexVersionTracker
    ) {
        this.autocompleteEngine = autocompleteEngine;
        this.autocompleteCacheManager = autocompleteCacheManager;
        this.indexVersionTracker = indexVersionTracker;
    }

    @Override
    public AutocompleteExecutionResult suggest(String prefix, int limit) {
        long indexVersion = indexVersionTracker.currentVersion();
        if (prefix == null || prefix.isBlank() || limit <= 0) {
            return new AutocompleteExecutionResult(List.of(), CacheStatus.NONE, indexVersion);
        }

        String cacheKey = CacheKeyBuilder.autocompleteKey(indexVersion, prefix, limit);
        CacheLookupResult<List<String>> lookup = autocompleteCacheManager.get(cacheKey);
        if (lookup.value().isPresent()) {
            return new AutocompleteExecutionResult(lookup.value().get(), lookup.status(), indexVersion);
        }

        List<String> suggestions = List.copyOf(autocompleteEngine.suggest(prefix, limit));
        autocompleteCacheManager.put(cacheKey, suggestions);
        return new AutocompleteExecutionResult(suggestions, CacheStatus.MISS, indexVersion);
    }
}

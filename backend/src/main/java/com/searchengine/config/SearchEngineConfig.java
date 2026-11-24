package com.searchengine.config;

import com.searchengine.analysis.StandardTextAnalyzer;
import com.searchengine.analysis.TextAnalyzer;
import com.searchengine.autocomplete.AutocompleteEngine;
import com.searchengine.autocomplete.TrieAutocompleteEngine;
import com.searchengine.cache.L1LruCache;
import com.searchengine.cache.SearchCache;
import com.searchengine.index.InMemoryInvertedIndex;
import com.searchengine.index.SearchIndexWriter;
import com.searchengine.ranking.Bm25Scorer;
import com.searchengine.ranking.ScoringStrategy;
import com.searchengine.service.CachedSearchResult;
import com.searchengine.service.SnippetGenerator;
import com.searchengine.sync.IndexEventBus;
import com.searchengine.sync.LocalIndexEventBus;
import java.time.Duration;
import java.util.List;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Spring configuration wiring the framework-free core search engine components.
 */
@Configuration
public class SearchEngineConfig {

    @Bean
    public TextAnalyzer textAnalyzer() {
        return StandardTextAnalyzer.defaultAnalyzer();
    }

    @Bean
    public InMemoryInvertedIndex inMemoryInvertedIndex(TextAnalyzer textAnalyzer) {
        return new InMemoryInvertedIndex(textAnalyzer);
    }

    @Bean
    public AutocompleteEngine autocompleteEngine() {
        return new TrieAutocompleteEngine();
    }

    @Bean
    public ScoringStrategy scoringStrategy() {
        return new Bm25Scorer();
    }

    @Bean
    public SnippetGenerator snippetGenerator() {
        return new SnippetGenerator();
    }

    @Bean("searchResultCache")
    public SearchCache<String, CachedSearchResult> searchResultCache(CacheProperties cacheProperties) {
        return new L1LruCache<>(
                cacheProperties.l1MaxSize(),
                Duration.ofSeconds(cacheProperties.l1TtlSeconds())
        );
    }

    @Bean("autocompleteCache")
    public SearchCache<String, List<String>> autocompleteCache(CacheProperties cacheProperties) {
        return new L1LruCache<>(
                cacheProperties.l1MaxSize(),
                Duration.ofSeconds(cacheProperties.l1TtlSeconds())
        );
    }

    @Bean
    @ConditionalOnProperty(name = "app.sync.provider", havingValue = "local", matchIfMissing = true)
    public IndexEventBus localIndexEventBus(
            SearchIndexWriter searchIndexWriter,
            AutocompleteEngine autocompleteEngine,
            @Qualifier("searchResultCache") SearchCache<String, CachedSearchResult> searchResultCache,
            @Qualifier("autocompleteCache") SearchCache<String, List<String>> autocompleteCache
    ) {
        return new LocalIndexEventBus(searchIndexWriter, autocompleteEngine, searchResultCache, autocompleteCache);
    }
}

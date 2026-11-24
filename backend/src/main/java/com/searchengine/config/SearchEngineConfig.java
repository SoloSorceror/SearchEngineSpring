package com.searchengine.config;

import com.searchengine.analysis.StandardTextAnalyzer;
import com.searchengine.analysis.TextAnalyzer;
import com.searchengine.autocomplete.AutocompleteEngine;
import com.searchengine.autocomplete.TrieAutocompleteEngine;
import com.searchengine.cache.L1LruCache;
import com.searchengine.cache.NoOpSearchCache;
import com.searchengine.cache.SearchCache;
import com.searchengine.cache.TwoTierCacheManager;
import com.searchengine.cache.redis.RedisL2Cache;
import com.searchengine.index.InMemoryInvertedIndex;
import com.searchengine.index.SearchIndexWriter;
import com.searchengine.ranking.Bm25Scorer;
import com.searchengine.ranking.ScoringStrategy;
import com.searchengine.service.CachedSearchResult;
import com.searchengine.service.SnippetGenerator;
import com.searchengine.sync.BatchOnlyEventBus;
import com.searchengine.sync.IndexEventBus;
import com.searchengine.sync.LocalIndexEventBus;
import java.time.Duration;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Spring configuration wiring the framework-free core search engine components and cache tiers.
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

    @Bean("searchCacheManager")
    public TwoTierCacheManager<String, CachedSearchResult> searchCacheManager(
            CacheProperties cacheProperties,
            ObjectProvider<StringRedisTemplate> redisTemplateProvider,
            ObjectProvider<ObjectMapper> objectMapperProvider
    ) {
        SearchCache<String, CachedSearchResult> l1 = new L1LruCache<>(
                cacheProperties.l1MaxSize(),
                Duration.ofSeconds(cacheProperties.l1TtlSeconds())
        );
        SearchCache<String, CachedSearchResult> l2 = createL2Cache(
                cacheProperties,
                redisTemplateProvider,
                objectMapperProvider,
                new TypeReference<CachedSearchResult>() {}
        );
        return new TwoTierCacheManager<>(l1, l2);
    }

    @Bean("autocompleteCacheManager")
    public TwoTierCacheManager<String, List<String>> autocompleteCacheManager(
            CacheProperties cacheProperties,
            ObjectProvider<StringRedisTemplate> redisTemplateProvider,
            ObjectProvider<ObjectMapper> objectMapperProvider
    ) {
        SearchCache<String, List<String>> l1 = new L1LruCache<>(
                cacheProperties.l1MaxSize(),
                Duration.ofSeconds(cacheProperties.l1TtlSeconds())
        );
        SearchCache<String, List<String>> l2 = createL2Cache(
                cacheProperties,
                redisTemplateProvider,
                objectMapperProvider,
                new TypeReference<List<String>>() {}
        );
        return new TwoTierCacheManager<>(l1, l2);
    }

    @Bean
    @ConditionalOnProperty(name = "app.sync.provider", havingValue = "local", matchIfMissing = true)
    public IndexEventBus localIndexEventBus(
            SearchIndexWriter searchIndexWriter,
            AutocompleteEngine autocompleteEngine,
            @Qualifier("searchCacheManager") TwoTierCacheManager<String, CachedSearchResult> searchCacheManager,
            @Qualifier("autocompleteCacheManager") TwoTierCacheManager<String, List<String>> autocompleteCacheManager
    ) {
        return new LocalIndexEventBus(searchIndexWriter, autocompleteEngine, searchCacheManager, autocompleteCacheManager);
    }

    @Bean
    @ConditionalOnProperty(name = "app.sync.provider", havingValue = "batch")
    public IndexEventBus batchOnlyEventBus() {
        return new BatchOnlyEventBus();
    }

    private <V> SearchCache<String, V> createL2Cache(
            CacheProperties cacheProperties,
            ObjectProvider<StringRedisTemplate> redisTemplateProvider,
            ObjectProvider<ObjectMapper> objectMapperProvider,
            TypeReference<V> valueType
    ) {
        if (!cacheProperties.l2Enabled()) {
            return new NoOpSearchCache<>();
        }
        StringRedisTemplate redisTemplate = redisTemplateProvider.getIfAvailable();
        if (redisTemplate == null) {
            return new NoOpSearchCache<>();
        }
        ObjectMapper objectMapper = objectMapperProvider.getIfAvailable(ObjectMapper::new);
        return new RedisL2Cache<>(
                redisTemplate,
                objectMapper,
                valueType,
                Duration.ofSeconds(cacheProperties.l2TtlSeconds())
        );
    }
}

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
import com.searchengine.sync.IndexVersionTracker;
import com.searchengine.sync.LocalIndexEventBus;
import com.searchengine.sync.LocalIndexVersionTracker;
import com.searchengine.sync.RedisIndexVersionTracker;
import com.searchengine.sync.RedisPubSubIndexEventBus;
import java.time.Duration;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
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
    public IndexVersionTracker indexVersionTracker(
            @Value("${app.sync.provider:local}") String syncProvider,
            ObjectProvider<StringRedisTemplate> redisTemplateProvider
    ) {
        if ("redis".equalsIgnoreCase(syncProvider)) {
            StringRedisTemplate redisTemplate = redisTemplateProvider.getIfAvailable();
            if (redisTemplate != null) {
                return new RedisIndexVersionTracker(redisTemplate);
            }
        }
        return new LocalIndexVersionTracker();
    }

    @Bean
    @ConditionalOnProperty(name = "app.sync.provider", havingValue = "local", matchIfMissing = true)
    public IndexEventBus localIndexEventBus(
            SearchIndexWriter searchIndexWriter,
            AutocompleteEngine autocompleteEngine,
            @Qualifier("searchCacheManager") TwoTierCacheManager<String, CachedSearchResult> searchCacheManager,
            @Qualifier("autocompleteCacheManager") TwoTierCacheManager<String, List<String>> autocompleteCacheManager,
            IndexVersionTracker indexVersionTracker
    ) {
        return new LocalIndexEventBus(
                searchIndexWriter,
                autocompleteEngine,
                searchCacheManager,
                autocompleteCacheManager,
                indexVersionTracker
        );
    }

    @Bean
    @ConditionalOnProperty(name = "app.sync.provider", havingValue = "batch")
    public IndexEventBus batchOnlyEventBus() {
        return new BatchOnlyEventBus();
    }

    @Bean
    @ConditionalOnProperty(name = "app.sync.provider", havingValue = "redis")
    public RedisPubSubIndexEventBus redisPubSubIndexEventBus(
            StringRedisTemplate redisTemplate,
            ObjectProvider<ObjectMapper> objectMapperProvider,
            SearchIndexWriter searchIndexWriter,
            AutocompleteEngine autocompleteEngine,
            @Qualifier("searchCacheManager") TwoTierCacheManager<String, CachedSearchResult> searchCacheManager,
            @Qualifier("autocompleteCacheManager") TwoTierCacheManager<String, List<String>> autocompleteCacheManager,
            IndexVersionTracker indexVersionTracker,
            InstanceProperties instanceProperties
    ) {
        ObjectMapper objectMapper = objectMapperProvider.getIfAvailable(ObjectMapper::new);
        return new RedisPubSubIndexEventBus(
                redisTemplate,
                objectMapper,
                searchIndexWriter,
                autocompleteEngine,
                searchCacheManager,
                autocompleteCacheManager,
                indexVersionTracker,
                instanceProperties.instanceId()
        );
    }

    @Bean
    @ConditionalOnProperty(name = "app.sync.provider", havingValue = "redis")
    public RedisMessageListenerContainer redisIndexEventListenerContainer(
            RedisConnectionFactory connectionFactory,
            RedisPubSubIndexEventBus redisPubSubIndexEventBus
    ) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener(
                redisPubSubIndexEventBus,
                new ChannelTopic(RedisPubSubIndexEventBus.INDEX_EVENTS_CHANNEL)
        );
        return container;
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

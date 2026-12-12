package com.searchengine.sync;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.searchengine.analysis.StandardTextAnalyzer;
import com.searchengine.autocomplete.TrieAutocompleteEngine;
import com.searchengine.cache.L1LruCache;
import com.searchengine.cache.NoOpSearchCache;
import com.searchengine.cache.TwoTierCacheManager;
import com.searchengine.domain.DocumentRecord;
import com.searchengine.index.InMemoryInvertedIndex;
import com.searchengine.service.CachedSearchResult;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.connection.DefaultMessage;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class RedisPubSubIndexEventBusTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    private ObjectMapper objectMapper;

    // Node 1 (writer)
    private InMemoryInvertedIndex node1Index;
    private TrieAutocompleteEngine node1Trie;
    private TwoTierCacheManager<String, CachedSearchResult> node1SearchCache;
    private TwoTierCacheManager<String, List<String>> node1AutoCache;
    private LocalIndexVersionTracker node1Version;
    private RedisPubSubIndexEventBus node1Bus;

    // Node 2 (peer replica)
    private InMemoryInvertedIndex node2Index;
    private TrieAutocompleteEngine node2Trie;
    private TwoTierCacheManager<String, CachedSearchResult> node2SearchCache;
    private TwoTierCacheManager<String, List<String>> node2AutoCache;
    private LocalIndexVersionTracker node2Version;
    private RedisPubSubIndexEventBus node2Bus;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();

        node1Index = new InMemoryInvertedIndex(StandardTextAnalyzer.defaultAnalyzer());
        node1Trie = new TrieAutocompleteEngine();
        node1SearchCache = new TwoTierCacheManager<>(
                new L1LruCache<>(32, Duration.ofSeconds(60)), new NoOpSearchCache<>());
        node1AutoCache = new TwoTierCacheManager<>(
                new L1LruCache<>(32, Duration.ofSeconds(60)), new NoOpSearchCache<>());
        node1Version = new LocalIndexVersionTracker();
        node1Bus = new RedisPubSubIndexEventBus(
                redisTemplate, objectMapper, node1Index, node1Trie,
                node1SearchCache, node1AutoCache, node1Version, "engine-1");

        node2Index = new InMemoryInvertedIndex(StandardTextAnalyzer.defaultAnalyzer());
        node2Trie = new TrieAutocompleteEngine();
        node2SearchCache = new TwoTierCacheManager<>(
                new L1LruCache<>(32, Duration.ofSeconds(60)), new NoOpSearchCache<>());
        node2AutoCache = new TwoTierCacheManager<>(
                new L1LruCache<>(32, Duration.ofSeconds(60)), new NoOpSearchCache<>());
        node2Version = new LocalIndexVersionTracker();
        node2Bus = new RedisPubSubIndexEventBus(
                redisTemplate, objectMapper, node2Index, node2Trie,
                node2SearchCache, node2AutoCache, node2Version, "engine-2");
    }

    @Test
    void publishUpdatesOriginImmediatelyAndBroadcastSyncsPeerReplicaAndInvalidatesL1() {
        node1SearchCache.put("search:v0:redis:10", new CachedSearchResult(0, List.of()));
        node2SearchCache.put("search:v0:redis:10", new CachedSearchResult(0, List.of()));

        DocumentRecord doc = new DocumentRecord(
                10L, "Redis PubSub Sync", "Live replication across engine replicas", Instant.parse("2026-12-12T10:00:00Z"));
        node1Bus.publishDocumentAdded(doc);

        // Origin node updated immediately (read-your-own-writes)
        assertThat(node1Index.getDocumentCount()).isEqualTo(1);
        assertThat(node1Trie.suggest("redis", 5)).contains("redis pubsub sync");
        assertThat(node1Version.currentVersion()).isEqualTo(1L);
        assertThat(node1SearchCache.get("search:v0:redis:10").value()).isEmpty();

        // Capture JSON broadcast and deliver to both origin (self-echo) and peer replica
        ArgumentCaptor<String> payloadCaptor = ArgumentCaptor.forClass(String.class);
        verify(redisTemplate).convertAndSend(eq(RedisPubSubIndexEventBus.INDEX_EVENTS_CHANNEL), payloadCaptor.capture());

        byte[] channelBytes = RedisPubSubIndexEventBus.INDEX_EVENTS_CHANNEL.getBytes(StandardCharsets.UTF_8);
        byte[] bodyBytes = payloadCaptor.getValue().getBytes(StandardCharsets.UTF_8);
        DefaultMessage pubSubMessage = new DefaultMessage(channelBytes, bodyBytes);

        node1Bus.onMessage(pubSubMessage, channelBytes);
        node2Bus.onMessage(pubSubMessage, channelBytes);

        // Peer replica synced cleanly at same version with L1 cleared
        assertThat(node2Index.getDocumentCount()).isEqualTo(1);
        assertThat(node2Trie.suggest("redis", 5)).contains("redis pubsub sync");
        assertThat(node2Version.currentVersion()).isEqualTo(1L);
        assertThat(node2SearchCache.get("search:v0:redis:10").value()).isEmpty();
    }

    @Test
    void publishFailsOpenWhenRedisBroadcastThrows() {
        doThrow(new RedisConnectionFailureException("Redis down"))
                .when(redisTemplate).convertAndSend(anyString(), anyString());

        DocumentRecord doc = new DocumentRecord(11L, "Fail Open Test", "Local node stays fresh", Instant.now());
        node1Bus.publishDocumentAdded(doc);

        assertThat(node1Index.getDocumentCount()).isEqualTo(1);
        assertThat(node1Version.currentVersion()).isEqualTo(1L);
    }
}

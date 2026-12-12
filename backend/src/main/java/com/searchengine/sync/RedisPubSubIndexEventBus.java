package com.searchengine.sync;

import com.searchengine.autocomplete.AutocompleteEngine;
import com.searchengine.cache.TwoTierCacheManager;
import com.searchengine.domain.DocumentRecord;
import com.searchengine.index.SearchIndexWriter;
import com.searchengine.service.CachedSearchResult;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.databind.ObjectMapper;

/**
 * Distributed {@link IndexEventBus} backed by Redis Pub/Sub.
 *
 * <p>On document ingestion, the writing node atomically bumps the cluster index epoch, updates its
 * own in-memory structures immediately for read-your-own-writes consistency, and broadcasts the
 * event so peer replicas apply the same document and advance to the new cache key epoch.
 */
public class RedisPubSubIndexEventBus implements IndexEventBus, MessageListener {

    public static final String INDEX_EVENTS_CHANNEL = "search:index:events";

    private static final Logger log = LoggerFactory.getLogger(RedisPubSubIndexEventBus.class);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final SearchIndexWriter indexWriter;
    private final AutocompleteEngine autocompleteEngine;
    private final TwoTierCacheManager<String, CachedSearchResult> searchCacheManager;
    private final TwoTierCacheManager<String, List<String>> autocompleteCacheManager;
    private final IndexVersionTracker versionTracker;
    private final String instanceId;

    public RedisPubSubIndexEventBus(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            SearchIndexWriter indexWriter,
            AutocompleteEngine autocompleteEngine,
            TwoTierCacheManager<String, CachedSearchResult> searchCacheManager,
            TwoTierCacheManager<String, List<String>> autocompleteCacheManager,
            IndexVersionTracker versionTracker,
            String instanceId
    ) {
        this.redisTemplate = Objects.requireNonNull(redisTemplate, "redisTemplate must not be null");
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
        this.indexWriter = Objects.requireNonNull(indexWriter, "indexWriter must not be null");
        this.autocompleteEngine = Objects.requireNonNull(autocompleteEngine, "autocompleteEngine must not be null");
        this.searchCacheManager = Objects.requireNonNull(searchCacheManager, "searchCacheManager must not be null");
        this.autocompleteCacheManager = Objects.requireNonNull(autocompleteCacheManager, "autocompleteCacheManager must not be null");
        this.versionTracker = Objects.requireNonNull(versionTracker, "versionTracker must not be null");
        this.instanceId = Objects.requireNonNull(instanceId, "instanceId must not be null");
    }

    @Override
    public void publishDocumentAdded(DocumentRecord document) {
        if (document == null) {
            return;
        }
        long nextVersion = versionTracker.incrementVersion();
        applyLocalUpdate(document, nextVersion);

        DocumentIndexEvent event = new DocumentIndexEvent(document, nextVersion, instanceId);
        try {
            String payload = objectMapper.writeValueAsString(event);
            redisTemplate.convertAndSend(INDEX_EVENTS_CHANNEL, payload);
            log.info("Broadcasted Document #{} from '{}' on channel '{}' (indexVersion=v{})",
                    document.id(), instanceId, INDEX_EVENTS_CHANNEL, nextVersion);
        } catch (Exception ex) {
            log.warn("Failed to broadcast Document #{} over Redis Pub/Sub; local node updated at v{}: {}",
                    document.id(), nextVersion, ex.getMessage());
        }
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        if (message == null || message.getBody() == null || message.getBody().length == 0) {
            return;
        }
        try {
            String payload = new String(message.getBody(), StandardCharsets.UTF_8);
            DocumentIndexEvent event = objectMapper.readValue(payload, DocumentIndexEvent.class);
            if (event == null || event.document() == null) {
                return;
            }
            if (instanceId.equals(event.originInstanceId())) {
                versionTracker.syncTo(event.indexVersion());
                return;
            }
            applyLocalUpdate(event.document(), event.indexVersion());
            log.info("Synced Document #{} from peer '{}' into '{}' (indexVersion=v{})",
                    event.document().id(), event.originInstanceId(), instanceId, versionTracker.currentVersion());
        } catch (Exception ex) {
            log.warn("Failed to process Redis Pub/Sub index event on '{}': {}", instanceId, ex.getMessage());
        }
    }

    private void applyLocalUpdate(DocumentRecord document, long targetVersion) {
        indexWriter.indexDocument(document);
        autocompleteEngine.indexDocument(document);
        versionTracker.syncTo(targetVersion);
        searchCacheManager.invalidateLocal();
        autocompleteCacheManager.invalidateLocal();
    }
}

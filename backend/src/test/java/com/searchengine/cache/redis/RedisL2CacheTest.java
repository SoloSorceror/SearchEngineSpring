package com.searchengine.cache.redis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.searchengine.api.dto.SearchResultItem;
import com.searchengine.service.CachedSearchResult;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class RedisL2CacheTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOps;

    private ObjectMapper objectMapper;
    private RedisL2Cache<CachedSearchResult> searchCache;
    private RedisL2Cache<List<String>> autocompleteCache;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        searchCache = new RedisL2Cache<>(
                redisTemplate,
                objectMapper,
                new TypeReference<>() {},
                Duration.ofSeconds(300)
        );
        autocompleteCache = new RedisL2Cache<>(
                redisTemplate,
                objectMapper,
                new TypeReference<>() {},
                Duration.ofSeconds(300)
        );
    }

    @Test
    void serializesAndDeserializesCachedSearchResultAndSuggestionLists() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);

        CachedSearchResult expectedSearch = new CachedSearchResult(
                1,
                List.of(new SearchResultItem(42L, "Redis L2", "Shared cache", 3.5))
        );
        searchCache.put("search:v0:redis:10", expectedSearch);

        ArgumentCaptor<String> jsonCaptor = ArgumentCaptor.forClass(String.class);
        verify(valueOps).set(eq("search:v0:redis:10"), jsonCaptor.capture(), eq(Duration.ofSeconds(300)));

        when(valueOps.get("search:v0:redis:10")).thenReturn(jsonCaptor.getValue());
        assertThat(searchCache.get("search:v0:redis:10")).contains(expectedSearch);

        List<String> expectedSuggestions = List.of("redis", "redis cache");
        autocompleteCache.put("auto:v0:red:5", expectedSuggestions);

        ArgumentCaptor<String> listCaptor = ArgumentCaptor.forClass(String.class);
        verify(valueOps).set(eq("auto:v0:red:5"), listCaptor.capture(), eq(Duration.ofSeconds(300)));

        when(valueOps.get("auto:v0:red:5")).thenReturn(listCaptor.getValue());
        assertThat(autocompleteCache.get("auto:v0:red:5")).contains(expectedSuggestions);
    }

    @Test
    void failsOpenGracefullyWhenRedisIsUnavailable() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get("search:v0:java:10"))
                .thenThrow(new RedisConnectionFailureException("Redis down"));
        doThrow(new RedisConnectionFailureException("Redis down"))
                .when(valueOps).set(anyString(), anyString(), any(Duration.class));
        when(redisTemplate.delete("search:v0:java:10"))
                .thenThrow(new RedisConnectionFailureException("Redis down"));

        assertThat(searchCache.get("search:v0:java:10")).isEmpty();
        searchCache.put("search:v0:java:10", new CachedSearchResult(0, List.of()));
        searchCache.invalidate("search:v0:java:10");
        searchCache.clear();
        assertThat(searchCache.size()).isEqualTo(-1);
    }
}

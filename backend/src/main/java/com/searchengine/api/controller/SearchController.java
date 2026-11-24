package com.searchengine.api.controller;

import com.searchengine.api.dto.ResponseMeta;
import com.searchengine.api.dto.SearchResponse;
import com.searchengine.config.InstanceProperties;
import com.searchengine.service.SearchExecutionResult;
import com.searchengine.service.SearchService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoint for full-text BM25 document search.
 */
@Validated
@RestController
@RequestMapping("/api/search")
public class SearchController {

    private static final String CACHE_MISS = "MISS";
    private static final long INITIAL_INDEX_VERSION = 0L;

    private final SearchService searchService;
    private final InstanceProperties instanceProperties;

    public SearchController(SearchService searchService, InstanceProperties instanceProperties) {
        this.searchService = searchService;
        this.instanceProperties = instanceProperties;
    }

    @GetMapping
    public ResponseEntity<SearchResponse> search(
            @RequestParam
            @NotBlank(message = "Query parameter 'q' must not be blank")
            String q,

            @RequestParam(defaultValue = "10")
            @Min(value = 1, message = "Limit must be at least 1")
            @Max(value = 50, message = "Limit must not exceed 50")
            int limit
    ) {
        long startNanos = System.nanoTime();
        String trimmedQuery = q.trim();
        SearchExecutionResult result = searchService.search(trimmedQuery, limit);

        ResponseMeta meta = ResponseMeta.of(
                instanceProperties.instanceId(),
                CACHE_MISS,
                INITIAL_INDEX_VERSION,
                startNanos
        );
        return ResponseEntity.ok(new SearchResponse(trimmedQuery, result.totalHits(), result.results(), meta));
    }
}

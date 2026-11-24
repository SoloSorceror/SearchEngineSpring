package com.searchengine.api.controller;

import com.searchengine.api.dto.AutocompleteResponse;
import com.searchengine.api.dto.ResponseMeta;
import com.searchengine.config.InstanceProperties;
import com.searchengine.service.AutocompleteExecutionResult;
import com.searchengine.service.AutocompleteService;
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
 * REST endpoint providing Trie-based autocomplete suggestions.
 */
@Validated
@RestController
@RequestMapping("/api/autocomplete")
public class AutocompleteController {

    private static final long INITIAL_INDEX_VERSION = 0L;

    private final AutocompleteService autocompleteService;
    private final InstanceProperties instanceProperties;

    public AutocompleteController(AutocompleteService autocompleteService, InstanceProperties instanceProperties) {
        this.autocompleteService = autocompleteService;
        this.instanceProperties = instanceProperties;
    }

    @GetMapping
    public ResponseEntity<AutocompleteResponse> autocomplete(
            @RequestParam
            @NotBlank(message = "Query parameter 'prefix' must not be blank")
            String prefix,

            @RequestParam(defaultValue = "5")
            @Min(value = 1, message = "Limit must be at least 1")
            @Max(value = 20, message = "Limit must not exceed 20")
            int limit
    ) {
        long startNanos = System.nanoTime();
        String trimmedPrefix = prefix.trim();
        AutocompleteExecutionResult result = autocompleteService.suggest(trimmedPrefix, limit);

        ResponseMeta meta = ResponseMeta.of(
                instanceProperties.instanceId(),
                result.cacheStatus().name(),
                INITIAL_INDEX_VERSION,
                startNanos
        );
        return ResponseEntity.ok(new AutocompleteResponse(trimmedPrefix, result.suggestions(), meta));
    }
}

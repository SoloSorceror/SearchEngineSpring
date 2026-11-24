package com.searchengine.config;

import com.searchengine.analysis.StandardTextAnalyzer;
import com.searchengine.analysis.TextAnalyzer;
import com.searchengine.autocomplete.AutocompleteEngine;
import com.searchengine.autocomplete.TrieAutocompleteEngine;
import com.searchengine.index.InMemoryInvertedIndex;
import com.searchengine.index.SearchIndexWriter;
import com.searchengine.ranking.Bm25Scorer;
import com.searchengine.ranking.ScoringStrategy;
import com.searchengine.service.SnippetGenerator;
import com.searchengine.sync.IndexEventBus;
import com.searchengine.sync.LocalIndexEventBus;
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

    @Bean
    @ConditionalOnProperty(name = "app.sync.provider", havingValue = "local", matchIfMissing = true)
    public IndexEventBus localIndexEventBus(
            SearchIndexWriter searchIndexWriter,
            AutocompleteEngine autocompleteEngine
    ) {
        return new LocalIndexEventBus(searchIndexWriter, autocompleteEngine);
    }
}

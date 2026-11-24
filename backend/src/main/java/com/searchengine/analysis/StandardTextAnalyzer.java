package com.searchengine.analysis;

import java.util.List;
import java.util.Objects;

/**
 * Configurable pipeline combining a {@link TextTokenizer} with an ordered chain of {@link TokenFilter}s.
 */
public class StandardTextAnalyzer implements TextAnalyzer {

    private final TextTokenizer tokenizer;
    private final List<TokenFilter> filters;

    public StandardTextAnalyzer(TextTokenizer tokenizer, List<TokenFilter> filters) {
        this.tokenizer = Objects.requireNonNull(tokenizer, "tokenizer must not be null");
        this.filters = List.copyOf(Objects.requireNonNull(filters, "filters must not be null"));
    }

    /**
     * Creates the default English analysis pipeline: Regex -> Lowercase -> StopWords -> SimpleStemmer.
     */
    public static StandardTextAnalyzer defaultAnalyzer() {
        return new StandardTextAnalyzer(
                new RegexTokenizer(),
                List.of(
                        new LowercaseFilter(),
                        new StopWordFilter(),
                        new SimpleStemmerFilter()
                )
        );
    }

    @Override
    public List<String> analyze(String text) {
        List<String> tokens = tokenizer.tokenize(text);
        for (TokenFilter filter : filters) {
            if (tokens.isEmpty()) {
                return List.of();
            }
            tokens = filter.apply(tokens);
        }
        return List.copyOf(tokens);
    }
}

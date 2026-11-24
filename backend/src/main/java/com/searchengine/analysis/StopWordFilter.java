package com.searchengine.analysis;

import java.util.List;
import java.util.Set;

/**
 * Removes high-frequency English stop words that carry little retrieval signal.
 */
public class StopWordFilter implements TokenFilter {

    public static final Set<String> DEFAULT_STOP_WORDS = Set.of(
            "a", "an", "and", "are", "as", "at", "be", "but", "by",
            "for", "if", "in", "into", "is", "it", "no", "not", "of",
            "on", "or", "such", "that", "the", "their", "then", "there",
            "these", "they", "this", "to", "was", "will", "with"
    );

    private final Set<String> stopWords;

    public StopWordFilter() {
        this(DEFAULT_STOP_WORDS);
    }

    public StopWordFilter(Set<String> stopWords) {
        this.stopWords = Set.copyOf(stopWords);
    }

    @Override
    public List<String> apply(List<String> tokens) {
        if (tokens == null || tokens.isEmpty()) {
            return List.of();
        }
        return tokens.stream()
                .filter(token -> !stopWords.contains(token))
                .toList();
    }
}

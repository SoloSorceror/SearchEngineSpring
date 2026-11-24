package com.searchengine.analysis;

import java.util.List;
import java.util.Locale;

/**
 * Normalizes all tokens to lowercase using {@link Locale#ROOT}.
 */
public class LowercaseFilter implements TokenFilter {

    @Override
    public List<String> apply(List<String> tokens) {
        if (tokens == null || tokens.isEmpty()) {
            return List.of();
        }
        return tokens.stream()
                .map(token -> token.toLowerCase(Locale.ROOT))
                .toList();
    }
}

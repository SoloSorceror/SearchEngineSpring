package com.searchengine.cache;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Builds deterministic, versioned cache keys from normalized user queries and prefixes.
 */
public final class CacheKeyBuilder {

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private CacheKeyBuilder() {
    }

    public static String searchKey(long indexVersion, String query, int limit) {
        return "search:v" + indexVersion + ":" + normalize(query) + ":" + limit;
    }

    public static String autocompleteKey(long indexVersion, String prefix, int limit) {
        return "auto:v" + indexVersion + ":" + normalize(prefix) + ":" + limit;
    }

    private static String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        return WHITESPACE.matcher(raw.trim().toLowerCase(Locale.ROOT)).replaceAll(" ");
    }
}

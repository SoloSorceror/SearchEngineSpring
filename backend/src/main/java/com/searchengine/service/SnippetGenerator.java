package com.searchengine.service;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Generates concise contextual excerpts centered around the first matched query term.
 */
public class SnippetGenerator {

    private static final int DEFAULT_MAX_LENGTH = 160;
    private static final int LEAD_IN_CHARS = 45;
    private static final Pattern WORD_PATTERN = Pattern.compile("[a-zA-Z0-9]{2,}");

    public String generate(String text, String rawQuery) {
        if (text == null || text.isBlank()) {
            return "";
        }
        String normalized = text.trim().replaceAll("\\s+", " ");
        if (normalized.length() <= DEFAULT_MAX_LENGTH) {
            return normalized;
        }

        int matchIndex = findFirstMatchIndex(normalized, rawQuery);
        int maxStart = Math.max(0, normalized.length() - DEFAULT_MAX_LENGTH);
        int start = Math.min(maxStart, Math.max(0, matchIndex - LEAD_IN_CHARS));
        if (start > 0) {
            int spaceAfterStart = normalized.indexOf(' ', start);
            if (spaceAfterStart > 0 && spaceAfterStart < matchIndex) {
                start = spaceAfterStart + 1;
            }
        }

        int end = Math.min(normalized.length(), start + DEFAULT_MAX_LENGTH);
        if (end < normalized.length()) {
            int lastSpace = normalized.lastIndexOf(' ', end);
            if (lastSpace > start + 40) {
                end = lastSpace;
            }
        }

        StringBuilder snippet = new StringBuilder();
        if (start > 0) {
            snippet.append("...");
        }
        snippet.append(normalized, start, end);
        if (end < normalized.length()) {
            snippet.append("...");
        }
        return snippet.toString();
    }

    private int findFirstMatchIndex(String text, String rawQuery) {
        if (rawQuery == null || rawQuery.isBlank()) {
            return 0;
        }
        String lowerText = text.toLowerCase(Locale.ROOT);
        Matcher matcher = WORD_PATTERN.matcher(rawQuery.toLowerCase(Locale.ROOT));
        int earliest = Integer.MAX_VALUE;
        while (matcher.find()) {
            int idx = lowerText.indexOf(matcher.group());
            if (idx >= 0 && idx < earliest) {
                earliest = idx;
            }
        }
        return earliest == Integer.MAX_VALUE ? 0 : earliest;
    }
}

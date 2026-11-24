package com.searchengine.analysis;

import java.util.List;
import java.util.Set;

/**
 * Lightweight, guarded English suffix stemmer preserving short and technical terms.
 */
public class SimpleStemmerFilter implements TokenFilter {

    private static final Set<Character> DEDUP_CONSONANTS = Set.of('b', 'd', 'g', 'l', 'm', 'n', 'p', 'r', 't');
    private static final List<String> SIBILANT_ES_ENDINGS = List.of("ches", "shes", "xes", "zes", "sses");

    @Override
    public List<String> apply(List<String> tokens) {
        if (tokens == null || tokens.isEmpty()) {
            return List.of();
        }
        return tokens.stream()
                .map(this::stem)
                .toList();
    }

    private String stem(String token) {
        if (token.length() < 4 || isNumeric(token)) {
            return token;
        }
        if (token.endsWith("ies") && token.length() > 4) {
            return token.substring(0, token.length() - 3) + "y";
        }
        if (token.endsWith("ing") && token.length() > 5) {
            String candidate = token.substring(0, token.length() - 3);
            if (candidate.length() >= 3 && containsVowel(candidate)) {
                return deduplicateTrailingConsonant(candidate);
            }
        }
        if (token.endsWith("ed") && token.length() > 4 && !token.endsWith("eed")) {
            String candidate = token.substring(0, token.length() - 2);
            if (candidate.length() >= 3 && containsVowel(candidate)) {
                return deduplicateTrailingConsonant(candidate);
            }
        }
        if (endsWithAny(token, SIBILANT_ES_ENDINGS)) {
            return token.substring(0, token.length() - 2);
        }
        if (token.endsWith("s") && !token.endsWith("ss") && !token.endsWith("us") && !token.endsWith("is")) {
            return token.substring(0, token.length() - 1);
        }
        return token;
    }

    private boolean isNumeric(String token) {
        for (int i = 0; i < token.length(); i++) {
            if (!Character.isDigit(token.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private boolean containsVowel(String value) {
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == 'a' || c == 'e' || c == 'i' || c == 'o' || c == 'u') {
                return true;
            }
        }
        return false;
    }

    private boolean endsWithAny(String token, List<String> suffixes) {
        for (String suffix : suffixes) {
            if (token.endsWith(suffix)) {
                return true;
            }
        }
        return false;
    }

    private String deduplicateTrailingConsonant(String stem) {
        int len = stem.length();
        if (len >= 2) {
            char last = stem.charAt(len - 1);
            char secondLast = stem.charAt(len - 2);
            if (last == secondLast && DEDUP_CONSONANTS.contains(last)) {
                return stem.substring(0, len - 1);
            }
        }
        return stem;
    }
}

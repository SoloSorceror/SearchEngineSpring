package com.searchengine.analysis;

import java.util.List;

/**
 * Converts raw text into normalized, searchable index terms.
 */
public interface TextAnalyzer {

    /**
     * Analyzes raw text using identical normalization rules for both indexing and querying.
     */
    List<String> analyze(String text);
}

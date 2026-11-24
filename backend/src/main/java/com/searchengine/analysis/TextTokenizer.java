package com.searchengine.analysis;

import java.util.List;

/**
 * Splits raw input text into raw token strings prior to filtering.
 */
public interface TextTokenizer {

    /**
     * Tokenizes the provided text into an ordered list of raw tokens.
     */
    List<String> tokenize(String text);
}

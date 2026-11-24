package com.searchengine.analysis;

import java.util.List;

/**
 * Transformation step in the text analysis pipeline.
 */
@FunctionalInterface
public interface TokenFilter {

    /**
     * Transforms an ordered list of tokens into a filtered list.
     */
    List<String> apply(List<String> tokens);
}

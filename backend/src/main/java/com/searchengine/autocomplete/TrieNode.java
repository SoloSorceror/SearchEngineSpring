package com.searchengine.autocomplete;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/**
 * Package-private Trie node storing character transitions and terminal term weights.
 */
final class TrieNode {

    private final Map<Character, TrieNode> children = new HashMap<>();
    private boolean endOfTerm;
    private String term;
    private long frequency;

    TrieNode getChild(char ch) {
        return children.get(ch);
    }

    TrieNode getOrCreateChild(char ch) {
        return children.computeIfAbsent(ch, _ -> new TrieNode());
    }

    Collection<TrieNode> getChildren() {
        return children.values();
    }

    boolean isEndOfTerm() {
        return endOfTerm;
    }

    String getTerm() {
        return term;
    }

    long getFrequency() {
        return frequency;
    }

    /**
     * Marks this node as a terminal term and accumulates its weight.
     *
     * @return {@code true} if this term was newly added to the Trie
     */
    boolean markTerm(String normalizedTerm, long weight) {
        boolean newlyAdded = !this.endOfTerm;
        this.endOfTerm = true;
        this.term = normalizedTerm;
        this.frequency += weight;
        return newlyAdded;
    }
}

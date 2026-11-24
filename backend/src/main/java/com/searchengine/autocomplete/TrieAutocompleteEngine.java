package com.searchengine.autocomplete;

import com.searchengine.analysis.StopWordFilter;
import com.searchengine.domain.DocumentRecord;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.regex.Pattern;

/**
 * Thread-safe Hybrid Trie indexing natural unstemmed words and full normalized document titles.
 */
public class TrieAutocompleteEngine implements AutocompleteEngine {

    private static final long TITLE_PHRASE_WEIGHT = 5L;
    private static final long TITLE_WORD_WEIGHT = 3L;
    private static final long BODY_WORD_WEIGHT = 1L;
    private static final int MIN_WORD_LENGTH = 2;
    private static final int MAX_DFS_NODES = 10_000;
    private static final Pattern NON_ALPHANUMERIC = Pattern.compile("[^a-z0-9]+");

    private static final Comparator<SuggestionEntry> MIN_HEAP_ORDER = Comparator
            .comparingLong(SuggestionEntry::frequency)
            .thenComparing(SuggestionEntry::term, Comparator.reverseOrder());

    private final ReentrantReadWriteLock rwLock = new ReentrantReadWriteLock();

    // Guarded by rwLock
    private TrieNode root = new TrieNode();
    private final Set<Long> indexedDocIds = new HashSet<>();
    private int termCount = 0;

    @Override
    public void indexDocument(DocumentRecord document) {
        Objects.requireNonNull(document, "document must not be null");
        if (document.id() == null) {
            throw new IllegalArgumentException("Document ID must not be null when indexing autocomplete");
        }
        Lock writeLock = rwLock.writeLock();
        writeLock.lock();
        try {
            indexDocumentUnlocked(document);
        } finally {
            writeLock.unlock();
        }
    }

    @Override
    public void indexAll(List<DocumentRecord> documents) {
        if (documents == null || documents.isEmpty()) {
            return;
        }
        Lock writeLock = rwLock.writeLock();
        writeLock.lock();
        try {
            for (DocumentRecord document : documents) {
                Objects.requireNonNull(document, "document must not be null");
                if (document.id() == null) {
                    throw new IllegalArgumentException("Document ID must not be null when indexing autocomplete");
                }
                indexDocumentUnlocked(document);
            }
        } finally {
            writeLock.unlock();
        }
    }

    @Override
    public List<String> suggest(String prefix, int limit) {
        if (prefix == null || prefix.isBlank() || limit <= 0) {
            return List.of();
        }
        String normalized = normalizePhrase(prefix);
        if (normalized.isEmpty()) {
            return List.of();
        }

        Lock readLock = rwLock.readLock();
        readLock.lock();
        try {
            List<String> directMatches = findTopK(normalized, limit);
            if (!directMatches.isEmpty()) {
                return directMatches;
            }

            // Smart multi-word fallback: preserve earlier words and autocomplete only the trailing token
            int lastSpace = normalized.lastIndexOf(' ');
            if (lastSpace > 0) {
                String head = normalized.substring(0, lastSpace + 1);
                String lastToken = normalized.substring(lastSpace + 1);
                if (!lastToken.isEmpty()) {
                    List<String> tokenMatches = findTopK(lastToken, limit);
                    if (!tokenMatches.isEmpty()) {
                        return tokenMatches.stream()
                                .map(match -> head + match)
                                .toList();
                    }
                }
            }
            return List.of();
        } finally {
            readLock.unlock();
        }
    }

    @Override
    public void clear() {
        Lock writeLock = rwLock.writeLock();
        writeLock.lock();
        try {
            root = new TrieNode();
            indexedDocIds.clear();
            termCount = 0;
        } finally {
            writeLock.unlock();
        }
    }

    @Override
    public int getIndexedTermCount() {
        Lock readLock = rwLock.readLock();
        readLock.lock();
        try {
            return termCount;
        } finally {
            readLock.unlock();
        }
    }

    private void indexDocumentUnlocked(DocumentRecord document) {
        if (!indexedDocIds.add(document.id())) {
            return;
        }

        String normalizedTitle = normalizePhrase(document.title());
        if (normalizedTitle.length() >= MIN_WORD_LENGTH) {
            insertTerm(normalizedTitle, TITLE_PHRASE_WEIGHT);
            insertWords(normalizedTitle, TITLE_WORD_WEIGHT);
        }

        String normalizedBody = normalizePhrase(document.information());
        if (!normalizedBody.isEmpty()) {
            insertWords(normalizedBody, BODY_WORD_WEIGHT);
        }
    }

    private void insertWords(String normalizedPhrase, long weight) {
        String[] words = normalizedPhrase.split(" ");
        for (String word : words) {
            if (word.length() >= MIN_WORD_LENGTH && !StopWordFilter.DEFAULT_STOP_WORDS.contains(word)) {
                insertTerm(word, weight);
            }
        }
    }

    private void insertTerm(String term, long weight) {
        TrieNode current = root;
        for (int i = 0; i < term.length(); i++) {
            current = current.getOrCreateChild(term.charAt(i));
        }
        if (current.markTerm(term, weight)) {
            termCount++;
        }
    }

    private List<String> findTopK(String normalizedPrefix, int limit) {
        TrieNode prefixNode = traverseToNode(normalizedPrefix);
        if (prefixNode == null) {
            return List.of();
        }

        PriorityQueue<SuggestionEntry> minHeap = new PriorityQueue<>(MIN_HEAP_ORDER);
        int[] visitedNodes = {0};
        collectSuggestions(prefixNode, limit, minHeap, visitedNodes);

        if (minHeap.isEmpty()) {
            return List.of();
        }
        List<SuggestionEntry> sorted = new ArrayList<>(minHeap);
        sorted.sort(MIN_HEAP_ORDER.reversed());
        return sorted.stream()
                .map(SuggestionEntry::term)
                .toList();
    }

    private TrieNode traverseToNode(String prefix) {
        TrieNode current = root;
        for (int i = 0; i < prefix.length(); i++) {
            current = current.getChild(prefix.charAt(i));
            if (current == null) {
                return null;
            }
        }
        return current;
    }

    private void collectSuggestions(
            TrieNode node,
            int limit,
            PriorityQueue<SuggestionEntry> minHeap,
            int[] visitedNodes
    ) {
        if (visitedNodes[0] >= MAX_DFS_NODES) {
            return;
        }
        visitedNodes[0]++;

        if (node.isEndOfTerm()) {
            minHeap.offer(new SuggestionEntry(node.getTerm(), node.getFrequency()));
            if (minHeap.size() > limit) {
                minHeap.poll();
            }
        }

        for (TrieNode child : node.getChildren()) {
            if (visitedNodes[0] >= MAX_DFS_NODES) {
                break;
            }
            collectSuggestions(child, limit, minHeap, visitedNodes);
        }
    }

    private String normalizePhrase(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        return NON_ALPHANUMERIC.matcher(raw.toLowerCase(Locale.ROOT)).replaceAll(" ").trim();
    }

    private record SuggestionEntry(String term, long frequency) {
    }
}

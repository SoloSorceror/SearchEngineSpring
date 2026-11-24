package com.searchengine.index;

import com.searchengine.analysis.TextAnalyzer;
import com.searchengine.domain.DocumentRecord;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Pure-Java, field-weighted in-memory inverted index tracking separate title and body statistics.
 */
public class InMemoryInvertedIndex implements SearchIndexReader, SearchIndexWriter {

    private final TextAnalyzer textAnalyzer;
    private final FieldIndex titleIndex = new FieldIndex();
    private final FieldIndex bodyIndex = new FieldIndex();
    private final Map<Long, DocumentRecord> documents = new HashMap<>();

    public InMemoryInvertedIndex(TextAnalyzer textAnalyzer) {
        this.textAnalyzer = Objects.requireNonNull(textAnalyzer, "textAnalyzer must not be null");
    }

    @Override
    public void indexDocument(DocumentRecord document) {
        Objects.requireNonNull(document, "document must not be null");
        if (document.id() == null) {
            throw new IllegalArgumentException("Document ID must not be null when indexing");
        }
        // Idempotent guard prevents inflating docLengths/totalTokenCount on duplicate events
        if (documents.containsKey(document.id())) {
            return;
        }

        List<String> titleTokens = textAnalyzer.analyze(document.title());
        List<String> bodyTokens = textAnalyzer.analyze(document.information());

        documents.put(document.id(), document);
        titleIndex.indexDocument(document.id(), titleTokens);
        bodyIndex.indexDocument(document.id(), bodyTokens);
    }

    @Override
    public void indexAll(List<DocumentRecord> docs) {
        if (docs == null || docs.isEmpty()) {
            return;
        }
        for (DocumentRecord doc : docs) {
            indexDocument(doc);
        }
    }

    @Override
    public void clear() {
        documents.clear();
        titleIndex.clear();
        bodyIndex.clear();
    }

    @Override
    public Set<Long> findCandidateDocIds(List<String> queryTerms) {
        if (queryTerms == null || queryTerms.isEmpty()) {
            return Set.of();
        }
        Set<Long> candidates = new HashSet<>();
        for (String term : queryTerms) {
            if (term == null || term.isBlank()) {
                continue;
            }
            candidates.addAll(titleIndex.getMatchingDocIds(term));
            candidates.addAll(bodyIndex.getMatchingDocIds(term));
        }
        return Set.copyOf(candidates);
    }

    @Override
    public Optional<DocumentRecord> getDocument(Long docId) {
        return Optional.ofNullable(documents.get(docId));
    }

    @Override
    public int getDocumentCount() {
        return documents.size();
    }

    @Override
    public int getTermFrequency(SearchField field, String term, Long docId) {
        if (term == null || docId == null) {
            return 0;
        }
        return fieldFor(field).getTermFrequency(term, docId);
    }

    @Override
    public int getDocumentFrequency(SearchField field, String term) {
        if (term == null) {
            return 0;
        }
        return fieldFor(field).getDocumentFrequency(term);
    }

    @Override
    public int getDocumentLength(SearchField field, Long docId) {
        if (docId == null) {
            return 0;
        }
        return fieldFor(field).getDocumentLength(docId);
    }

    @Override
    public double getAverageDocumentLength(SearchField field) {
        return fieldFor(field).getAverageDocumentLength();
    }

    private FieldIndex fieldFor(SearchField field) {
        Objects.requireNonNull(field, "field must not be null");
        return switch (field) {
            case TITLE -> titleIndex;
            case BODY -> bodyIndex;
        };
    }
}

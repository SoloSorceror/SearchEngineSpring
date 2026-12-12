package com.searchengine.index;

import com.searchengine.analysis.TextAnalyzer;
import com.searchengine.domain.DocumentRecord;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Function;

/**
 * Thread-safe, field-weighted in-memory inverted index guarded by {@link ReentrantReadWriteLock}.
 */
public class InMemoryInvertedIndex implements SearchIndexReader, SearchIndexWriter {

    private final TextAnalyzer textAnalyzer;
    private final ReentrantReadWriteLock rwLock = new ReentrantReadWriteLock();

    // Guarded by rwLock
    private final FieldIndex titleIndex = new FieldIndex();
    private final FieldIndex bodyIndex = new FieldIndex();
    private final Map<Long, DocumentRecord> documents = new HashMap<>();
    private final SearchIndexReader unlockedReader = new UnlockedSnapshotReader();

    public InMemoryInvertedIndex(TextAnalyzer textAnalyzer) {
        this.textAnalyzer = Objects.requireNonNull(textAnalyzer, "textAnalyzer must not be null");
    }

    @Override
    public <T> T withReadLock(Function<SearchIndexReader, T> action) {
        Objects.requireNonNull(action, "action must not be null");
        Lock readLock = rwLock.readLock();
        readLock.lock();
        try {
            return action.apply(unlockedReader);
        } finally {
            readLock.unlock();
        }
    }

    @Override
    public void indexDocument(DocumentRecord document) {
        Objects.requireNonNull(document, "document must not be null");
        if (document.id() == null) {
            throw new IllegalArgumentException("Document ID must not be null when indexing");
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
    public void indexAll(List<DocumentRecord> docs) {
        if (docs == null || docs.isEmpty()) {
            return;
        }
        Lock writeLock = rwLock.writeLock();
        writeLock.lock();
        try {
            for (DocumentRecord doc : docs) {
                Objects.requireNonNull(doc, "document must not be null");
                if (doc.id() == null) {
                    throw new IllegalArgumentException("Document ID must not be null when indexing");
                }
                indexDocumentUnlocked(doc);
            }
        } finally {
            writeLock.unlock();
        }
    }

    @Override
    public void clear() {
        Lock writeLock = rwLock.writeLock();
        writeLock.lock();
        try {
            documents.clear();
            titleIndex.clear();
            bodyIndex.clear();
        } finally {
            writeLock.unlock();
        }
    }

    @Override
    public Set<Long> findCandidateDocIds(List<String> queryTerms) {
        if (queryTerms == null || queryTerms.isEmpty()) {
            return Set.of();
        }
        Lock readLock = rwLock.readLock();
        readLock.lock();
        try {
            Set<Long> candidates = new HashSet<>();
            for (String term : queryTerms) {
                if (term == null || term.isBlank()) {
                    continue;
                }
                candidates.addAll(titleIndex.rawMatchingDocIds(term));
                candidates.addAll(bodyIndex.rawMatchingDocIds(term));
            }
            return Set.copyOf(candidates);
        } finally {
            readLock.unlock();
        }
    }

    @Override
    public Optional<DocumentRecord> getDocument(Long docId) {
        if (docId == null) {
            return Optional.empty();
        }
        Lock readLock = rwLock.readLock();
        readLock.lock();
        try {
            return Optional.ofNullable(documents.get(docId));
        } finally {
            readLock.unlock();
        }
    }

    @Override
    public int getDocumentCount() {
        Lock readLock = rwLock.readLock();
        readLock.lock();
        try {
            return documents.size();
        } finally {
            readLock.unlock();
        }
    }

    @Override
    public int getTermFrequency(SearchField field, String term, Long docId) {
        if (term == null || docId == null) {
            return 0;
        }
        Lock readLock = rwLock.readLock();
        readLock.lock();
        try {
            return fieldFor(field).getTermFrequency(term, docId);
        } finally {
            readLock.unlock();
        }
    }

    @Override
    public int getDocumentFrequency(SearchField field, String term) {
        if (term == null) {
            return 0;
        }
        Lock readLock = rwLock.readLock();
        readLock.lock();
        try {
            return fieldFor(field).getDocumentFrequency(term);
        } finally {
            readLock.unlock();
        }
    }

    @Override
    public int getDocumentLength(SearchField field, Long docId) {
        if (docId == null) {
            return 0;
        }
        Lock readLock = rwLock.readLock();
        readLock.lock();
        try {
            return fieldFor(field).getDocumentLength(docId);
        } finally {
            readLock.unlock();
        }
    }

    @Override
    public double getAverageDocumentLength(SearchField field) {
        Lock readLock = rwLock.readLock();
        readLock.lock();
        try {
            return fieldFor(field).getAverageDocumentLength();
        } finally {
            readLock.unlock();
        }
    }

    private void indexDocumentUnlocked(DocumentRecord document) {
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

    private FieldIndex fieldFor(SearchField field) {
        Objects.requireNonNull(field, "field must not be null");
        return switch (field) {
            case TITLE -> titleIndex;
            case BODY -> bodyIndex;
        };
    }

    /**
     * Lock-free reader view exposed exclusively inside {@link #withReadLock(Function)} where
     * {@code rwLock.readLock()} is already held, avoiding per-term re-entrant CAS lock traffic.
     */
    private final class UnlockedSnapshotReader implements SearchIndexReader {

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
                candidates.addAll(titleIndex.rawMatchingDocIds(term));
                candidates.addAll(bodyIndex.rawMatchingDocIds(term));
            }
            return Collections.unmodifiableSet(candidates);
        }

        @Override
        public Optional<DocumentRecord> getDocument(Long docId) {
            return docId == null ? Optional.empty() : Optional.ofNullable(documents.get(docId));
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

        @Override
        public <T> T withReadLock(Function<SearchIndexReader, T> action) {
            Objects.requireNonNull(action, "action must not be null");
            return action.apply(this);
        }
    }
}

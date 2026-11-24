package com.searchengine.service;

import com.searchengine.domain.DocumentRecord;
import java.util.List;

/**
 * Application service contract for creating and retrieving persisted documents.
 */
public interface DocumentService {

    /**
     * Persists a new document and returns its immutable domain representation.
     */
    DocumentRecord createDocument(String title, String information);

    /**
     * Retrieves a single document by ID, throwing {@link DocumentNotFoundException} if absent.
     */
    DocumentRecord getDocumentById(Long id);

    /**
     * Retrieves all persisted documents ordered deterministically by ID ascending.
     */
    List<DocumentRecord> getAllDocuments();

    /**
     * Returns the total number of persisted documents.
     */
    long countDocuments();
}

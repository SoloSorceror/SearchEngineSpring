package com.searchengine.service;

/**
 * Thrown when a requested document ID does not exist in persistence.
 */
public class DocumentNotFoundException extends RuntimeException {

    public DocumentNotFoundException(Long id) {
        super("Document not found with id: " + id);
    }
}

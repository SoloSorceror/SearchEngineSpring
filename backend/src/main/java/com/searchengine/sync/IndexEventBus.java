package com.searchengine.sync;

import com.searchengine.domain.DocumentRecord;

/**
 * Pluggable event bus for propagating document indexing events across engine nodes.
 */
public interface IndexEventBus {

    /**
     * Publishes a newly persisted document so search structures can index it.
     */
    void publishDocumentAdded(DocumentRecord document);
}

package com.searchengine.sync;

import com.searchengine.domain.DocumentRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Batch/Rolling-Restart {@link IndexEventBus} mode for multi-node v1 deployments.
 * Leaves local RAM indexes untouched after DB persistence so replicas remain 100% consistent
 * until the next rolling restart rebuilds every node from PostgreSQL.
 */
public class BatchOnlyEventBus implements IndexEventBus {

    private static final Logger log = LoggerFactory.getLogger(BatchOnlyEventBus.class);

    @Override
    public void publishDocumentAdded(DocumentRecord document) {
        if (document != null) {
            log.info("Document #{} persisted to PostgreSQL; queued for next rolling index refresh", document.id());
        }
    }
}

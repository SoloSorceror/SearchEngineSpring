package com.searchengine.sync;

import com.searchengine.domain.DocumentRecord;

/**
 * Broadcast payload published across Redis Pub/Sub whenever a document is persisted.
 */
public record DocumentIndexEvent(
        DocumentRecord document,
        long indexVersion,
        String originInstanceId
) {
}

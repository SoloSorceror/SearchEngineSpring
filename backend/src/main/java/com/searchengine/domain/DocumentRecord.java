package com.searchengine.domain;

import java.time.Instant;

/**
 * Framework-free immutable domain representation of an indexed document.
 *
 * @param id          unique auto-generated document identifier
 * @param title       document title
 * @param information main document body content
 * @param createdAt   creation timestamp in UTC
 */
public record DocumentRecord(
        Long id,
        String title,
        String information,
        Instant createdAt
) {
}

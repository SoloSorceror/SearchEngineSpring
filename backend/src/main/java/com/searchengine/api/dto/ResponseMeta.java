package com.searchengine.api.dto;

/**
 * Standard telemetry envelope attached to search engine API responses.
 *
 * @param servedBy     node identifier that handled this request
 * @param cacheStatus  cache outcome (NONE, MISS, L1_HIT, L2_HIT)
 * @param indexVersion active index version on the serving node
 * @param latencyMs    request processing duration in milliseconds
 */
public record ResponseMeta(
        String servedBy,
        String cacheStatus,
        long indexVersion,
        double latencyMs
) {

    /**
     * Builds a {@link ResponseMeta} measuring elapsed time since {@code startNanos}.
     */
    public static ResponseMeta of(String servedBy, String cacheStatus, long indexVersion, long startNanos) {
        double elapsedMs = Math.round(((System.nanoTime() - startNanos) / 1_000_000.0) * 100.0) / 100.0;
        return new ResponseMeta(servedBy, cacheStatus, indexVersion, elapsedMs);
    }
}

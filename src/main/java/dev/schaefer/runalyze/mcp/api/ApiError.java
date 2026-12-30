package dev.schaefer.runalyze.mcp.api;

import java.time.Instant;

/**
 * Sanitised error payload returned by the API.
 *
 * <p>Only a stable generic code and an optional correlation identifier are exposed.
 * Upstream messages, stack traces, tokens and health data are never included.
 *
 * @param code          stable machine-readable error code
 * @param correlationId optional correlation identifier for server-side log lookup
 * @param timestamp     time the error occurred
 */
public record ApiError(String code, String correlationId, Instant timestamp) {
}

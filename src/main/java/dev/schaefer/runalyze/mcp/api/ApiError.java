package dev.schaefer.runalyze.mcp.api;

import java.time.Instant;

/**
 * Error payload returned by the API.
 *
 * @param code      machine-readable error code
 * @param message   human-readable error message
 * @param timestamp time the error occurred
 */
public record ApiError(String code, String message, Instant timestamp) {
}

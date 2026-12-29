package dev.schaefer.runalyze.mcp.api;

import java.time.Instant;

/**
 * Response body of the health endpoint.
 *
 * @param status    service status, always {@code UP} when the endpoint responds
 * @param service   application name
 * @param version   application version
 * @param timestamp time the health check was served
 */
public record HealthResponse(String status, String service, String version, Instant timestamp) {
}

package dev.schaefer.runalyze.mcp.api;

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.time.Instant;
import java.util.UUID;

/**
 * Builds sanitised API error responses with a correlation identifier.
 */
final class ApiErrors {

    /** Response header carrying the same correlation identifier as the error body. */
    static final String CORRELATION_HEADER = "X-Correlation-ID";

    private ApiErrors() {
    }

    /**
     * Creates a new correlation identifier for one error response.
     *
     * @return unique correlation identifier
     */
    static String newCorrelationId() {
        return UUID.randomUUID().toString();
    }

    /**
     * Builds an error response with a newly generated correlation identifier.
     *
     * @param status HTTP status
     * @param code   stable generic error code
     * @return sanitised error response
     */
    static Response response(Response.Status status, String code) {
        return response(status, code, newCorrelationId());
    }

    /**
     * Builds an error response for the given correlation identifier.
     *
     * @param status        HTTP status
     * @param code          stable generic error code
     * @param correlationId correlation identifier
     * @return sanitised error response
     */
    static Response response(Response.Status status, String code, String correlationId) {
        ApiError error = new ApiError(code, correlationId, Instant.now());
        return Response.status(status)
                .type(MediaType.APPLICATION_JSON)
                .header(CORRELATION_HEADER, correlationId)
                .entity(error)
                .build();
    }
}

package dev.schaefer.runalyze.mcp.api;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.jboss.logging.Logger;

import java.time.Clock;
import java.util.UUID;

/**
 * Builds sanitised API error responses with a correlation identifier and logged detail.
 *
 * <p>Only the stable code, optional correlation identifier and logical timestamp are exposed.
 * Upstream messages, stack traces, tokens and health data never reach the response body.
 */
@ApplicationScoped
public class ApiErrors {

    /** Response header carrying the same correlation identifier as the error body. */
    static final String CORRELATION_HEADER = "X-Correlation-ID";

    private final Clock clock;

    @Inject
    public ApiErrors(Clock clock) {
        this.clock = clock;
    }

    /**
     * Creates a new correlation identifier for one error response.
     *
     * @return unique correlation identifier
     */
    String newCorrelationId() {
        return UUID.randomUUID().toString();
    }

    /**
     * Builds an error response with a newly generated correlation identifier.
     *
     * @param status HTTP status
     * @param code   stable generic error code
     * @return sanitised error response
     */
    Response response(Response.Status status, String code) {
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
    Response response(Response.Status status, String code, String correlationId) {
        ApiError error = new ApiError(code, correlationId, clock.instant());
        return Response.status(status)
                .type(MediaType.APPLICATION_JSON)
                .header(CORRELATION_HEADER, correlationId)
                .entity(error)
                .build();
    }

    /**
     * Logs a sanitised failure context and builds the corresponding error response.
     *
     * @param log       logger of the calling mapper/filter
     * @param status    HTTP status
     * @param code      stable generic error code
     * @param logDetail safe server-side detail, may be {@code null} or blank
     * @return sanitised error response
     */
    Response failure(Logger log, Response.Status status, String code, String logDetail) {
        String correlationId = newCorrelationId();
        String detail = logDetail == null || logDetail.isBlank() ? "" : " " + logDetail;
        if (status.getStatusCode() >= 500) {
            log.errorf("API failure [%s] status=%d code=%s%s",
                    correlationId, status.getStatusCode(), code, detail);
        } else {
            log.warnf("API failure [%s] status=%d code=%s%s",
                    correlationId, status.getStatusCode(), code, detail);
        }
        return response(status, code, correlationId);
    }
}

package dev.schaefer.runalyze.mcp.api;

import dev.schaefer.runalyze.mcp.coach.MissingRequiredMetricsException;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import org.jboss.logging.Logger;

/**
 * Maps missing required metric groups on manual generation to sanitised HTTP 409 responses.
 */
@Provider
public class MissingRequiredMetricsExceptionMapper
        implements ExceptionMapper<MissingRequiredMetricsException> {

    private static final Logger LOG = Logger.getLogger(MissingRequiredMetricsExceptionMapper.class);

    @Override
    public Response toResponse(MissingRequiredMetricsException exception) {
        String correlationId = ApiErrors.newCorrelationId();
        LOG.warnf("Recommendation generation rejected due to missing required metrics [%s]: %s",
                correlationId, exception.missingMetrics());
        return ApiErrors.response(
                Response.Status.CONFLICT, "MISSING_REQUIRED_METRICS", correlationId);
    }
}

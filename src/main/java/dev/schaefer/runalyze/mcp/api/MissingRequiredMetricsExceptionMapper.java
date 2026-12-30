package dev.schaefer.runalyze.mcp.api;

import dev.schaefer.runalyze.mcp.coach.MissingRequiredMetricsException;
import jakarta.inject.Inject;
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

    private final ApiErrors errors;

    @Inject
    public MissingRequiredMetricsExceptionMapper(ApiErrors errors) {
        this.errors = errors;
    }

    @Override
    public Response toResponse(MissingRequiredMetricsException exception) {
        return errors.failure(
                LOG,
                Response.Status.CONFLICT,
                "MISSING_REQUIRED_METRICS",
                "missing=" + exception.missingMetrics());
    }
}

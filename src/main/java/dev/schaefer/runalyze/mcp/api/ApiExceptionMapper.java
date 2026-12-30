package dev.schaefer.runalyze.mcp.api;

import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import org.jboss.logging.Logger;

/**
 * Maps {@link ApiException}s to sanitised HTTP error responses.
 */
@Provider
public class ApiExceptionMapper implements ExceptionMapper<ApiException> {

    private static final Logger LOG = Logger.getLogger(ApiExceptionMapper.class);

    @Override
    public Response toResponse(ApiException exception) {
        String correlationId = ApiErrors.newCorrelationId();
        LOG.warnf("API failure [%s] status=%d code=%s",
                correlationId, exception.status().getStatusCode(), exception.code());
        return ApiErrors.response(exception.status(), exception.code(), correlationId);
    }
}

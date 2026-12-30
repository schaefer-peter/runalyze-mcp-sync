package dev.schaefer.runalyze.mcp.api;

import jakarta.inject.Inject;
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

    private final ApiErrors errors;

    @Inject
    public ApiExceptionMapper(ApiErrors errors) {
        this.errors = errors;
    }

    @Override
    public Response toResponse(ApiException exception) {
        return errors.failure(LOG, exception.status(), exception.code(), "cause=ApiException");
    }
}

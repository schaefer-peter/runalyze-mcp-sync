package dev.schaefer.runalyze.mcp.api;

import dev.schaefer.runalyze.mcp.mcp.McpClientException;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import org.jboss.logging.Logger;

/**
 * Maps failures of the Runalyze MCP client to sanitised HTTP 503 responses.
 */
@Provider
public class McpClientExceptionMapper implements ExceptionMapper<McpClientException> {

    private static final Logger LOG = Logger.getLogger(McpClientExceptionMapper.class);

    private final ApiErrors errors;

    @Inject
    public McpClientExceptionMapper(ApiErrors errors) {
        this.errors = errors;
    }

    @Override
    public Response toResponse(McpClientException exception) {
        String detail = "class=" + exception.getClass().getSimpleName()
                + " message=" + exception.getMessage();
        return errors.failure(LOG, Response.Status.SERVICE_UNAVAILABLE, "MCP_UNAVAILABLE", detail);
    }
}

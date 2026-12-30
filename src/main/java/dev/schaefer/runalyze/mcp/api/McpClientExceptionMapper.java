package dev.schaefer.runalyze.mcp.api;

import dev.schaefer.runalyze.mcp.mcp.McpClientException;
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

    @Override
    public Response toResponse(McpClientException exception) {
        String correlationId = ApiErrors.newCorrelationId();
        LOG.warnf("MCP integration failure [%s] class=%s: %s",
                correlationId, exception.getClass().getSimpleName(), exception.getMessage());
        return ApiErrors.response(Response.Status.SERVICE_UNAVAILABLE, "MCP_UNAVAILABLE", correlationId);
    }
}

package dev.schaefer.runalyze.mcp.api;

import dev.schaefer.runalyze.mcp.mcp.McpClientException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

import java.time.Instant;

/**
 * Maps failures of the Runalyze MCP client to HTTP 503 responses.
 */
@Provider
public class McpClientExceptionMapper implements ExceptionMapper<McpClientException> {

    @Override
    public Response toResponse(McpClientException exception) {
        ApiError error = new ApiError("MCP_UNAVAILABLE", exception.getMessage(), Instant.now());
        return Response.status(Response.Status.SERVICE_UNAVAILABLE)
                .type(MediaType.APPLICATION_JSON)
                .entity(error)
                .build();
    }
}

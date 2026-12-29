package dev.schaefer.runalyze.mcp.mcp;

import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

/**
 * Low-level REST client for the Runalyze MCP server.
 *
 * <p>The base URL is configured via {@code quarkus.rest-client.runalyze-mcp.url}
 * (environment variable {@code RUNALYZE_MCP_URL}). Requests are sent to {@code <base-url>/mcp}.
 */
@RegisterRestClient(configKey = "runalyze-mcp")
@Path("/mcp")
public interface RunalyzeMcpTransport {

    /**
     * Sends a JSON-RPC request to the MCP endpoint.
     *
     * @param authorization optional {@code Authorization} header value
     * @param request       JSON-RPC request body
     * @return parsed JSON-RPC response
     */
    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    McpRpcResponse send(@HeaderParam(HttpHeaders.AUTHORIZATION) String authorization, McpRpcRequest request);
}

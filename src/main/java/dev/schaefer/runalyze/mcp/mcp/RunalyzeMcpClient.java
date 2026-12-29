package dev.schaefer.runalyze.mcp.mcp;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.WebApplicationException;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.rest.client.inject.RestClient;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

/**
 * Default {@link McpClient} implementation that talks JSON-RPC 2.0 to the Runalyze MCP server.
 */
@ApplicationScoped
public class RunalyzeMcpClient implements McpClient {

    private static final String JSON_RPC_VERSION = "2.0";
    private static final String METHOD_TOOLS_CALL = "tools/call";

    private final RunalyzeMcpTransport transport;
    private final String apiKey;
    private final AtomicLong requestId = new AtomicLong();

    @Inject
    public RunalyzeMcpClient(
            @RestClient RunalyzeMcpTransport transport,
            @ConfigProperty(name = "runalyze.mcp.api-key", defaultValue = "") String apiKey) {
        this.transport = transport;
        this.apiKey = apiKey;
    }

    @Override
    public String callTool(String toolName, Map<String, Object> arguments) {
        Objects.requireNonNull(toolName, "toolName must not be null");
        if (toolName.isBlank()) {
            throw new IllegalArgumentException("toolName must not be blank");
        }

        Map<String, Object> toolArguments = arguments == null ? Map.of() : arguments;
        McpRpcRequest request = new McpRpcRequest(
                JSON_RPC_VERSION,
                requestId.incrementAndGet(),
                METHOD_TOOLS_CALL,
                new McpCallParams(toolName, toolArguments));

        McpRpcResponse response;
        try {
            response = transport.send(authorizationHeader(), request);
        } catch (WebApplicationException e) {
            throw new McpClientException(
                    "Runalyze MCP server responded with HTTP " + e.getResponse().getStatus(), e);
        } catch (ProcessingException e) {
            throw new McpClientException("Failed to reach Runalyze MCP server", e);
        }

        return extractText(toolName, response);
    }

    private String authorizationHeader() {
        if (apiKey == null || apiKey.isBlank()) {
            return null;
        }
        return "Bearer " + apiKey.trim();
    }

    private String extractText(String toolName, McpRpcResponse response) {
        if (response == null) {
            throw new McpClientException("Runalyze MCP server returned an empty response");
        }
        if (response.error() != null) {
            McpRpcError error = response.error();
            throw new McpClientException("MCP error " + error.code() + ": " + error.message());
        }
        McpToolResult result = response.result();
        if (result == null) {
            throw new McpClientException("MCP response for tool '" + toolName + "' did not contain a result");
        }

        String text = result.content() == null ? "" : result.content().stream()
                .filter(Objects::nonNull)
                .map(McpContent::text)
                .filter(Objects::nonNull)
                .collect(Collectors.joining("\n"));

        if (Boolean.TRUE.equals(result.isError())) {
            throw new McpClientException("MCP tool '" + toolName + "' returned an error: " + text);
        }
        return text;
    }
}

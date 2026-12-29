package dev.schaefer.runalyze.mcp.mcp;

import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.client.transport.McpHttpClientTransportAuthorizationException;
import io.modelcontextprotocol.spec.McpError;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpTransportException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Default {@link McpClient} backed by the official MCP Java SDK and Streamable HTTP.
 *
 * <p>The SDK handles initialize/protocol negotiation, sessions, tool calls, structured
 * content and transport errors. This class translates SDK failures into sanitised
 * {@link McpClientException}s that never contain tokens or raw tool payloads.
 */
@ApplicationScoped
public class RunalyzeMcpClient implements McpClient {

    private static final Logger LOG = Logger.getLogger(RunalyzeMcpClient.class);
    private static final String DEFAULT_ENDPOINT = "/mcp";
    private static final String CLIENT_NAME = "runalyze-mcp-sync";
    private static final String CLIENT_VERSION = "0.1.0";

    private final String configuredUrl;
    private final String apiKey;
    private final Duration requestTimeout;
    private final Duration connectTimeout;
    private final Object lock = new Object();
    private volatile McpSyncClient client;

    @Inject
    public RunalyzeMcpClient(
            @ConfigProperty(name = "runalyze.mcp.url") String url,
            @ConfigProperty(name = "runalyze.mcp.api-key", defaultValue = "") String apiKey,
            @ConfigProperty(name = "runalyze.mcp.request-timeout-ms", defaultValue = "15000")
            long requestTimeoutMillis,
            @ConfigProperty(name = "runalyze.mcp.connect-timeout-ms", defaultValue = "5000")
            long connectTimeoutMillis) {
        this(url, apiKey, Duration.ofMillis(requestTimeoutMillis), Duration.ofMillis(connectTimeoutMillis));
    }

    /**
     * Creates a client for the given endpoint. Primarily useful for tests.
     *
     * @param url                  full MCP endpoint URL or base URL
     * @param apiKey               personal API token, may be blank
     * @param requestTimeout       timeout for MCP requests
     * @param connectTimeout       timeout for establishing HTTP connections
     */
    public RunalyzeMcpClient(String url, String apiKey, Duration requestTimeout, Duration connectTimeout) {
        this.configuredUrl = url;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.requestTimeout = requestTimeout;
        this.connectTimeout = connectTimeout;
    }

    @Override
    public String callTool(String toolName, Map<String, Object> arguments) {
        Objects.requireNonNull(toolName, "toolName must not be null");
        if (toolName.isBlank()) {
            throw new IllegalArgumentException("toolName must not be blank");
        }

        Map<String, Object> toolArguments = arguments == null ? Map.of() : arguments;
        McpSchema.CallToolRequest request = McpSchema.CallToolRequest.builder(toolName)
                .arguments(toolArguments)
                .build();
        return executeSanitised(toolName, () -> {
            McpSchema.CallToolResult result = sdkClient().callTool(request);
            return extractResult(toolName, result);
        });
    }

    @Override
    public List<McpToolContract> listTools() {
        return executeSanitised("tools/list", () -> {
            McpSchema.ListToolsResult result = sdkClient().listTools();
            List<McpToolContract> contracts = new ArrayList<>();
            if (result.tools() != null) {
                for (McpSchema.Tool tool : result.tools()) {
                    contracts.add(new McpToolContract(
                            tool.name(),
                            tool.description(),
                            tool.inputSchema(),
                            tool.outputSchema()));
                }
            }
            return List.copyOf(contracts);
        });
    }

    private <T> T executeSanitised(String action, Supplier<T> operation) {
        try {
            return operation.get();
        } catch (McpClientException e) {
            resetClient();
            throw e;
        } catch (RuntimeException e) {
            resetClient();
            throw translateFailure(action, e);
        }
    }

    private McpSyncClient sdkClient() {
        McpSyncClient current = client;
        if (current != null) {
            return current;
        }
        synchronized (lock) {
            if (client == null) {
                client = buildClient();
            }
            return client;
        }
    }

    private McpSyncClient buildClient() {
        if (configuredUrl == null || configuredUrl.isBlank()) {
            throw new McpClientException("Runalyze MCP URL is not configured");
        }
        URI uri = URI.create(configuredUrl.trim());
        if (uri.getScheme() == null || uri.getRawAuthority() == null) {
            throw new McpClientException("Runalyze MCP URL is invalid");
        }
        String baseUrl = uri.getScheme() + "://" + uri.getRawAuthority();
        String path = uri.getRawPath();
        String endpoint = path == null || path.isBlank() || "/".equals(path) ? DEFAULT_ENDPOINT : path;
        HttpClientStreamableHttpTransport transport = HttpClientStreamableHttpTransport.builder(baseUrl)
                .endpoint(endpoint)
                .connectTimeout(connectTimeout)
                .addHttpRequestCustomizer((builder, method, uriRequest, body, context) -> {
                    if (!apiKey.isBlank()) {
                        builder.header("Authorization", "Bearer " + apiKey);
                    }
                })
                .build();
        return io.modelcontextprotocol.client.McpClient.sync(transport)
                .clientInfo(McpSchema.Implementation.builder(CLIENT_NAME, CLIENT_VERSION).build())
                .requestTimeout(requestTimeout)
                .build();
    }

    private void resetClient() {
        synchronized (lock) {
            McpSyncClient current = client;
            client = null;
            if (current != null) {
                try {
                    current.close();
                } catch (RuntimeException e) {
                    LOG.debug("Failed to close MCP client after error");
                }
            }
        }
    }

    private String extractResult(String toolName, McpSchema.CallToolResult result) {
        if (result == null) {
            throw McpJson.invalidResponse(toolName);
        }
        if (Boolean.TRUE.equals(result.isError())) {
            throw new McpClientException("Runalyze MCP tool '" + toolName + "' returned an error");
        }
        if (result.structuredContent() != null) {
            try {
                return McpJson.write(result.structuredContent());
            } catch (RuntimeException e) {
                throw McpJson.invalidResponse(toolName);
            }
        }
        String text = result.content() == null ? "" : result.content().stream()
                .filter(Objects::nonNull)
                .filter(McpSchema.TextContent.class::isInstance)
                .map(content -> ((McpSchema.TextContent) content).text())
                .filter(Objects::nonNull)
                .collect(Collectors.joining("\n"));
        if (text.isBlank()) {
            throw McpJson.invalidResponse(toolName);
        }
        return text;
    }

    private McpClientException translateFailure(String action, Throwable error) {
        if (hasCause(error, McpHttpClientTransportAuthorizationException.class)) {
            return new McpClientException("Runalyze MCP authentication failed");
        }
        if (hasCause(error, McpError.class)) {
            return new McpClientException("Runalyze MCP protocol error while calling '" + action + "'");
        }
        if (hasCause(error, McpTransportException.class)) {
            return new McpClientException("Runalyze MCP transport failed while calling '" + action + "'");
        }
        if (hasCause(error, java.util.concurrent.TimeoutException.class)) {
            return new McpClientException("Runalyze MCP request timed out while calling '" + action + "'");
        }
        return new McpClientException("Runalyze MCP request failed while calling '" + action + "'");
    }

    private boolean hasCause(Throwable error, Class<? extends Throwable> type) {
        Throwable current = error;
        while (current != null) {
            if (type.isInstance(current)) {
                return true;
            }
            if (current.getCause() == current) {
                break;
            }
            current = current.getCause();
        }
        return false;
    }
}

package dev.schaefer.runalyze.mcp.mcp;

import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.client.transport.McpHttpClientTransportAuthorizationException;
import io.modelcontextprotocol.spec.McpError;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpTransportException;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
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

    /** Default official Runalyze MCP endpoint URL. */
    public static final String DEFAULT_URL = "https://runalyze.com/mcp";
    /** Default MCP request timeout in milliseconds. */
    public static final String DEFAULT_REQUEST_TIMEOUT_MS = "15000";
    /** Default MCP connection timeout in milliseconds. */
    public static final String DEFAULT_CONNECT_TIMEOUT_MS = "5000";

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
            @ConfigProperty(name = "runalyze.mcp.url", defaultValue = DEFAULT_URL) String url,
            @ConfigProperty(name = "runalyze.mcp.api-key") Optional<String> apiKey,
            @ConfigProperty(
                    name = "runalyze.mcp.request-timeout-ms",
                    defaultValue = DEFAULT_REQUEST_TIMEOUT_MS)
            long requestTimeoutMillis,
            @ConfigProperty(
                    name = "runalyze.mcp.connect-timeout-ms",
                    defaultValue = DEFAULT_CONNECT_TIMEOUT_MS)
            long connectTimeoutMillis) {
        this(
                url,
                apiKey.map(String::trim).filter(value -> !value.isEmpty()).orElse(""),
                Duration.ofMillis(requestTimeoutMillis),
                Duration.ofMillis(connectTimeoutMillis));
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
        return executeSanitised(toolName, activeClient -> {
            McpSchema.CallToolResult result = activeClient.callTool(request);
            return extractResult(toolName, result);
        });
    }

    @Override
    public List<McpToolContract> listTools() {
        return executeSanitised("tools/list", activeClient -> {
            McpSchema.ListToolsResult result = activeClient.listTools();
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

    private <T> T executeSanitised(String action, Function<McpSyncClient, T> operation) {
        while (true) {
            McpSyncClient activeClient;
            try {
                activeClient = sdkClient();
            } catch (McpClientException e) {
                throw e;
            } catch (RuntimeException e) {
                throw translateFailure(action, e);
            }
            synchronized (activeClient) {
                if (client != activeClient) {
                    continue;
                }
                try {
                    return operation.apply(activeClient);
                } catch (McpClientException e) {
                    throw e;
                } catch (RuntimeException e) {
                    if (shouldReset(e)) {
                        resetClient(activeClient);
                    }
                    throw translateFailure(action, e);
                }
            }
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
        URI uri;
        try {
            uri = URI.create(configuredUrl.trim());
        } catch (IllegalArgumentException e) {
            throw new McpClientException("Runalyze MCP URL is invalid");
        }
        if (uri.getScheme() == null || uri.getRawAuthority() == null
                || (!"http".equalsIgnoreCase(uri.getScheme())
                        && !"https".equalsIgnoreCase(uri.getScheme()))) {
            throw new McpClientException("Runalyze MCP URL is invalid");
        }
        if ("http".equalsIgnoreCase(uri.getScheme())
                && !apiKey.isBlank()
                && !isLoopbackHost(uri.getHost())) {
            throw new McpClientException("Runalyze MCP URL must use HTTPS for non-loopback hosts");
        }
        String baseUrl = uri.getScheme() + "://" + uri.getRawAuthority();
        String rawPath = uri.getRawPath();
        String path = rawPath == null ? "" : rawPath.replaceAll("/+$", "");
        String endpointPath = path.isEmpty()
                ? DEFAULT_ENDPOINT
                : path.endsWith(DEFAULT_ENDPOINT) ? path : path + DEFAULT_ENDPOINT;
        String query = uri.getRawQuery();
        String endpoint = query == null || query.isBlank() ? endpointPath : endpointPath + "?" + query;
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
                .initializationTimeout(requestTimeout)
                .requestTimeout(requestTimeout)
                .build();
    }

    private void resetClient(McpSyncClient failedClient) {
        McpSyncClient toClose = null;
        synchronized (lock) {
            if (client == failedClient) {
                client = null;
                toClose = failedClient;
            }
        }
        closeQuietly(toClose);
    }

    @PreDestroy
    void close() {
        McpSyncClient current;
        synchronized (lock) {
            current = client;
            client = null;
        }
        closeQuietly(current);
    }

    private void closeQuietly(McpSyncClient toClose) {
        if (toClose == null) {
            return;
        }
        try {
            toClose.close();
        } catch (RuntimeException e) {
            LOG.debug("Failed to close MCP client");
        }
    }

    private boolean shouldReset(Throwable error) {
        return !hasCause(error, McpError.class);
    }

    private String extractResult(String toolName, McpSchema.CallToolResult result) {
        if (result == null) {
            LOG.warnf("Runalyze MCP tool '%s' returned an invalid response", toolName);
            throw McpJson.invalidResponse(toolName);
        }
        if (Boolean.TRUE.equals(result.isError())) {
            LOG.warnf("Runalyze MCP tool '%s' returned an error", toolName);
            throw new McpClientException("Runalyze MCP tool '" + toolName + "' returned an error");
        }
        if (result.structuredContent() != null) {
            try {
                return McpJson.write(result.structuredContent());
            } catch (RuntimeException e) {
                LOG.warnf("Runalyze MCP tool '%s' returned an invalid response", toolName);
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
            LOG.warnf("Runalyze MCP tool '%s' returned an invalid response", toolName);
            throw McpJson.invalidResponse(toolName);
        }
        return text;
    }

    private boolean isLoopbackHost(String host) {
        if (host == null) {
            return false;
        }
        String normalized = host.toLowerCase(Locale.ROOT);
        if ("localhost".equals(normalized) || "::1".equals(normalized) || "[::1]".equals(normalized)) {
            return true;
        }
        String[] octets = normalized.split("\\.", -1);
        if (octets.length != 4 || !"127".equals(octets[0])) {
            return false;
        }
        for (int i = 1; i < octets.length; i++) {
            if (octets[i].isEmpty() || octets[i].length() > 3) {
                return false;
            }
            for (int j = 0; j < octets[i].length(); j++) {
                if (!Character.isDigit(octets[i].charAt(j))) {
                    return false;
                }
            }
            if (Integer.parseInt(octets[i]) > 255) {
                return false;
            }
        }
        return true;
    }

    private McpClientException translateFailure(String action, Throwable error) {
        LOG.warnf("Runalyze MCP failure while calling '%s': %s", action, failureDetails(error));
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

    private String failureDetails(Throwable error) {
        List<String> details = new ArrayList<>();
        Throwable current = error;
        while (current != null) {
            String detail = current.getClass().getSimpleName();
            if (current instanceof McpError mcpError
                    && mcpError.getJsonRpcError() != null
                    && mcpError.getJsonRpcError().code() != null) {
                detail += "(code=" + mcpError.getJsonRpcError().code() + ")";
            } else if (current instanceof McpHttpClientTransportAuthorizationException authError
                    && authError.getResponseInfo() != null) {
                detail += "(HTTP " + authError.getResponseInfo().statusCode() + ")";
            }
            details.add(detail);
            if (current.getCause() == current) {
                break;
            }
            current = current.getCause();
        }
        return String.join(" -> ", details);
    }
}

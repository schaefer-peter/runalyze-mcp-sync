package dev.schaefer.runalyze.mcp.mcp;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Minimal local Streamable HTTP MCP server used by tests. It never contacts the internet
 * and serves fixture-backed structured tool results.
 */
public class FakeRunalyzeMcpServer implements QuarkusTestResourceLifecycleManager {

    public enum Failure {
        NONE,
        AUTH,
        PROTOCOL_ERROR,
        TOOL_ERROR
    }

    private static final ObjectMapper MAPPER = new JsonMapper();
    private static final String FIXTURE_PATH = "/dev/schaefer/runalyze/mcp/mcp/fixtures/";

    private static final AtomicReference<String> URL = new AtomicReference<>();
    private static final AtomicReference<Failure> FAILURE = new AtomicReference<>(Failure.NONE);
    private static final List<String> CAPTURED_PATHS = new CopyOnWriteArrayList<>();
    private static final List<String> CAPTURED_AUTHORIZATIONS = new CopyOnWriteArrayList<>();
    private static final List<String> CAPTURED_BODIES = new CopyOnWriteArrayList<>();

    private HttpServer server;

    public static void reset() {
        FAILURE.set(Failure.NONE);
        CAPTURED_PATHS.clear();
        CAPTURED_AUTHORIZATIONS.clear();
        CAPTURED_BODIES.clear();
    }

    public static void setFailure(Failure failure) {
        FAILURE.set(failure);
    }

    public static String url() {
        return URL.get();
    }

    public static List<String> capturedPaths() {
        return List.copyOf(CAPTURED_PATHS);
    }

    public static List<String> capturedAuthorizations() {
        return List.copyOf(CAPTURED_AUTHORIZATIONS);
    }

    public static List<String> capturedBodies() {
        return List.copyOf(CAPTURED_BODIES);
    }

    public static JsonNode fixture(String name) {
        try (InputStream input = FakeRunalyzeMcpServer.class.getResourceAsStream(FIXTURE_PATH + name)) {
            if (input == null) {
                throw new IllegalStateException("Missing test fixture: " + name);
            }
            return MAPPER.readTree(input.readAllBytes());
        } catch (IOException e) {
            throw new IllegalStateException("Unable to read test fixture: " + name, e);
        }
    }

    @Override
    public Map<String, String> start() {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to start fake MCP server", e);
        }
        server.createContext("/mcp", this::handle);
        server.createContext("/prefix/mcp", this::handle);
        server.start();
        String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/mcp";
        URL.set(url);
        reset();
        return configOverrides(url);
    }

    protected Map<String, String> configOverrides(String url) {
        return Map.of(
                "runalyze.mcp.url", url,
                "runalyze.mcp.api-key", "test-token",
                "runalyze.mcp.request-timeout-ms", "5000",
                "runalyze.mcp.connect-timeout-ms", "2000",
                "coach.timezone", "Europe/Berlin",
                "coach.clock.fixed-instant", "2026-12-29T06:00:00Z");
    }

    @Override
    public void stop() {
        if (server != null) {
            server.stop(0);
        }
        URL.set(null);
    }

    private void handle(HttpExchange exchange) throws IOException {
        CAPTURED_PATHS.add(exchange.getRequestURI().getPath());
        CAPTURED_AUTHORIZATIONS.add(String.valueOf(exchange.getRequestHeaders().getFirst("Authorization")));
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        CAPTURED_BODIES.add(body);

        if (FAILURE.get() == Failure.AUTH) {
            writeJson(exchange, 401,
                    "{\"jsonrpc\":\"2.0\",\"id\":null,\"error\":{\"code\":-32001,"
                            + "\"message\":\"Missing authentication token: secret-auth-body\"}}");
            return;
        }

        JsonNode request = MAPPER.readTree(body);
        String method = request.path("method").asString("");
        JsonNode id = request.get("id");

        if (method.startsWith("notifications/")) {
            exchange.sendResponseHeaders(202, -1);
            exchange.close();
            return;
        }
        if ("initialize".equals(method)) {
            String protocolVersion = request.path("params").path("protocolVersion").asString("2025-06-18");
            ObjectNode result = MAPPER.createObjectNode();
            result.put("protocolVersion", protocolVersion);
            result.putObject("capabilities").putObject("tools");
            result.putObject("serverInfo").put("name", "fake-runalyze").put("version", "1.0.0");
            writeJson(exchange, 200, rpcResult(id, result));
            return;
        }
        if ("tools/list".equals(method)) {
            writeJson(exchange, 200, rpcResult(id, fixture("tools-list.json")));
            return;
        }
        if ("tools/call".equals(method)) {
            handleToolCall(exchange, id, request.path("params").path("name").asString(""));
            return;
        }

        writeJson(exchange, 200, "{\"jsonrpc\":\"2.0\",\"id\":" + id
                + ",\"error\":{\"code\":-32601,\"message\":\"Method not found: secret-protocol-body\"}}");
    }

    private void handleToolCall(HttpExchange exchange, JsonNode id, String toolName) throws IOException {
        if (FAILURE.get() == Failure.PROTOCOL_ERROR) {
            writeJson(exchange, 200, "{\"jsonrpc\":\"2.0\",\"id\":" + id
                    + ",\"error\":{\"code\":-32601,\"message\":\"Tool unavailable: secret-protocol-body\"}}");
            return;
        }
        if (FAILURE.get() == Failure.TOOL_ERROR) {
            writeJson(exchange, 200, rpcResult(id,
                    "{\"content\":[{\"type\":\"text\",\"text\":\"secret raw health payload\"}],"
                            + "\"isError\":true}"));
            return;
        }
        JsonNode structured = fixtureFor(toolName);
        ObjectNode result = MAPPER.createObjectNode();
        result.putArray("content").addObject()
                .put("type", "text")
                .put("text", MAPPER.writeValueAsString(structured));
        result.set("structuredContent", structured);
        result.put("isError", false);
        writeJson(exchange, 200, rpcResult(id, result));
    }

    private JsonNode fixtureFor(String toolName) {
        return switch (toolName) {
            case "get_sleep_summary" -> fixture("sleep-summary-response.json");
            case "get_hrv_trend" -> fixture("hrv-trend-response.json");
            case "get_calculations" -> fixture("calculations-response.json");
            case "get_activities" -> fixture("activities-response.json");
            case "get_health_diseases" -> fixture("health-diseases-response.json");
            default -> throw new IllegalArgumentException("Unknown fake tool: " + toolName);
        };
    }

    private String rpcResult(JsonNode id, JsonNode result) {
        ObjectNode response = MAPPER.createObjectNode();
        response.put("jsonrpc", "2.0");
        response.set("id", id);
        response.set("result", result);
        return MAPPER.writeValueAsString(response);
    }

    private String rpcResult(JsonNode id, String resultJson) {
        return rpcResult(id, MAPPER.readTree(resultJson));
    }

    private void writeJson(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }
}

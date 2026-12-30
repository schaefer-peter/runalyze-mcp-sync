package dev.schaefer.runalyze.mcp.api;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Minimal fake Runalyze MCP server that succeeds but returns no metric data. Used to test
 * the missing-required-data conflict response through the real HTTP API.
 */
public class EmptyMetricsMcpServer {

    private static final ObjectMapper MAPPER = new JsonMapper();

    private HttpServer server;

    /**
     * Starts the server and returns Quarkus config overrides pointing at it.
     *
     * @return config overrides for the fake server
     */
    public Map<String, String> start() {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to start empty metrics MCP server", e);
        }
        server.createContext("/mcp", this::handle);
        server.start();
        String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/mcp";
        return Map.of(
                "runalyze.mcp.url", url,
                "runalyze.mcp.api-key", "test-token",
                "runalyze.mcp.request-timeout-ms", "5000",
                "runalyze.mcp.connect-timeout-ms", "2000",
                "coach.timezone", "Europe/Berlin",
                "coach.clock.fixed-instant", "2026-12-29T06:00:00Z");
    }

    /**
     * Stops the server.
     */
    public void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    private void handle(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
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
            result.putObject("serverInfo").put("name", "empty-runalyze").put("version", "1.0.0");
            writeResult(exchange, id, result);
            return;
        }
        if ("tools/call".equals(method)) {
            String toolName = request.path("params").path("name").asString("");
            ObjectNode structured = MAPPER.createObjectNode();
            if (!"get_calculations".equals(toolName)) {
                structured.putArray("items");
            }
            ObjectNode result = MAPPER.createObjectNode();
            result.putArray("content").addObject()
                    .put("type", "text")
                    .put("text", MAPPER.writeValueAsString(structured));
            result.set("structuredContent", structured);
            result.put("isError", false);
            writeResult(exchange, id, result);
            return;
        }
        writeJson(exchange, 200, "{\"jsonrpc\":\"2.0\",\"id\":" + id
                + ",\"error\":{\"code\":-32601,\"message\":\"Method not found\"}}");
    }

    private void writeResult(HttpExchange exchange, JsonNode id, JsonNode result) throws IOException {
        ObjectNode response = MAPPER.createObjectNode();
        response.put("jsonrpc", "2.0");
        response.set("id", id);
        response.set("result", result);
        writeJson(exchange, 200, MAPPER.writeValueAsString(response));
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

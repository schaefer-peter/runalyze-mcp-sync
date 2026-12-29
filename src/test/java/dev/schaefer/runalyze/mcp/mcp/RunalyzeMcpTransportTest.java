package dev.schaefer.runalyze.mcp.mcp;

import com.sun.net.httpserver.HttpServer;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies the REST client wiring against a local mock MCP server.
 */
@QuarkusTest
@QuarkusTestResource(RunalyzeMcpTransportTest.MockMcpServer.class)
class RunalyzeMcpTransportTest {

    @Inject
    McpClient client;

    @BeforeEach
    void resetCapturedRequest() {
        MockMcpServer.CAPTURED_PATH.set(null);
        MockMcpServer.CAPTURED_AUTHORIZATION.set(null);
        MockMcpServer.CAPTURED_BODY.set(null);
    }

    @Test
    void postsJsonRpcRequestToMcpEndpointWithBearerToken() {
        String result = client.callTool("get-sleep-data", Map.of("date", "2026-12-29"));

        assertEquals("{\"sleepHours\":7.5}", result);
        assertEquals("/mcp", MockMcpServer.CAPTURED_PATH.get());
        assertEquals("Bearer test-token", MockMcpServer.CAPTURED_AUTHORIZATION.get());
        String body = MockMcpServer.CAPTURED_BODY.get();
        assertTrue(body.contains("\"jsonrpc\":\"2.0\""), body);
        assertTrue(body.contains("\"method\":\"tools/call\""), body);
        assertTrue(body.contains("\"name\":\"get-sleep-data\""), body);
        assertTrue(body.contains("\"date\":\"2026-12-29\""), body);
    }

    /**
     * Minimal HTTP server that answers {@code POST /mcp} with a JSON-RPC tool result.
     */
    public static class MockMcpServer implements QuarkusTestResourceLifecycleManager {

        static final AtomicReference<String> CAPTURED_PATH = new AtomicReference<>();
        static final AtomicReference<String> CAPTURED_AUTHORIZATION = new AtomicReference<>();
        static final AtomicReference<String> CAPTURED_BODY = new AtomicReference<>();

        private HttpServer server;

        @Override
        public Map<String, String> start() {
            try {
                server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            } catch (IOException e) {
                throw new IllegalStateException("Failed to start mock MCP server", e);
            }
            server.createContext("/mcp", exchange -> {
                CAPTURED_PATH.set(exchange.getRequestURI().getPath());
                CAPTURED_AUTHORIZATION.set(exchange.getRequestHeaders().getFirst("Authorization"));
                CAPTURED_BODY.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));

                String responseJson = "{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":{\"content\":["
                        + "{\"type\":\"text\",\"text\":\"{\\\"sleepHours\\\":7.5}\"}],\"isError\":false}}";
                byte[] response = responseJson.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, response.length);
                try (OutputStream output = exchange.getResponseBody()) {
                    output.write(response);
                }
            });
            server.start();

            return Map.of(
                    "quarkus.rest-client.runalyze-mcp.url",
                    "http://127.0.0.1:" + server.getAddress().getPort(),
                    "runalyze.mcp.api-key", "test-token");
        }

        @Override
        public void stop() {
            if (server != null) {
                server.stop(0);
            }
        }
    }
}

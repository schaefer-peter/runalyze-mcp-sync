package dev.schaefer.runalyze.mcp.mcp;

import jakarta.ws.rs.ProcessingException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RunalyzeMcpClientTest {

    @Test
    void sendsJsonRpcToolsCallAndReturnsJoinedTextContent() {
        AtomicReference<String> capturedAuthorization = new AtomicReference<>();
        AtomicReference<McpRpcRequest> capturedRequest = new AtomicReference<>();
        RunalyzeMcpTransport transport = (authorization, request) -> {
            capturedAuthorization.set(authorization);
            capturedRequest.set(request);
            return new McpRpcResponse(
                    "2.0",
                    request.id(),
                    new McpToolResult(
                            List.of(new McpContent("text", "line one"), new McpContent("text", "line two")),
                            false),
                    null);
        };
        RunalyzeMcpClient client = new RunalyzeMcpClient(transport, "secret-token");

        String result = client.callTool("get-sleep-data", Map.of("page", 1));

        assertEquals("line one\nline two", result);
        assertEquals("Bearer secret-token", capturedAuthorization.get());
        McpRpcRequest request = capturedRequest.get();
        assertEquals("2.0", request.jsonrpc());
        assertEquals("tools/call", request.method());
        assertEquals("get-sleep-data", request.params().name());
        assertEquals(Map.of("page", 1), request.params().arguments());
        assertNotNull(request.id());
    }

    @Test
    void omitsAuthorizationHeaderWhenNoApiKeyIsConfigured() {
        AtomicReference<String> capturedAuthorization = new AtomicReference<>("not-called");
        RunalyzeMcpTransport transport = (authorization, request) -> {
            capturedAuthorization.set(authorization);
            return new McpRpcResponse(
                    "2.0",
                    request.id(),
                    new McpToolResult(List.of(new McpContent("text", "ok")), false),
                    null);
        };
        RunalyzeMcpClient client = new RunalyzeMcpClient(transport, "  ");

        assertEquals("ok", client.callTool("ping", null));
        assertNull(capturedAuthorization.get());
    }

    @Test
    void throwsWhenServerReturnsJsonRpcError() {
        RunalyzeMcpTransport transport = (authorization, request) -> new McpRpcResponse(
                "2.0", request.id(), null, new McpRpcError(-32601, "Method not found"));
        RunalyzeMcpClient client = new RunalyzeMcpClient(transport, "");

        McpClientException exception = assertThrows(
                McpClientException.class, () -> client.callTool("missing", Map.of()));

        assertTrue(exception.getMessage().contains("Method not found"));
    }

    @Test
    void throwsWhenToolReportsAnError() {
        RunalyzeMcpTransport transport = (authorization, request) -> new McpRpcResponse(
                "2.0",
                request.id(),
                new McpToolResult(List.of(new McpContent("text", "rate limit exceeded")), true),
                null);
        RunalyzeMcpClient client = new RunalyzeMcpClient(transport, "");

        McpClientException exception = assertThrows(
                McpClientException.class, () -> client.callTool("get-sleep-data", Map.of()));

        assertTrue(exception.getMessage().contains("rate limit exceeded"));
    }

    @Test
    void wrapsTransportFailures() {
        RunalyzeMcpTransport transport = (authorization, request) -> {
            throw new ProcessingException("connection refused");
        };
        RunalyzeMcpClient client = new RunalyzeMcpClient(transport, "");

        McpClientException exception = assertThrows(
                McpClientException.class, () -> client.callTool("get-sleep-data", Map.of()));

        assertTrue(exception.getMessage().contains("Failed to reach"));
        assertInstanceOf(ProcessingException.class, exception.getCause());
    }
}

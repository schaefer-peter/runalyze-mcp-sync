package dev.schaefer.runalyze.mcp.mcp;

import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.net.ServerSocket;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
@QuarkusTestResource(FakeRunalyzeMcpServer.class)
class RunalyzeMcpClientTest {

    private static final ObjectMapper MAPPER = new JsonMapper();

    @Inject
    McpClient configuredClient;

    @BeforeEach
    void resetServer() {
        FakeRunalyzeMcpServer.reset();
    }

    @Test
    void configuredClientCallsToolThroughStreamableHttpWithBearerToken() {
        String result = configuredClient.callTool(
                "get_sleep_summary",
                Map.of("start_date", "2026-12-29", "end_date", "2026-12-29"));

        JsonNode expected = FakeRunalyzeMcpServer.fixture("sleep-summary-response.json");
        assertEquals(expected, MAPPER.readTree(result));
        assertEquals("/mcp", FakeRunalyzeMcpServer.capturedPaths().get(0));
        assertTrue(FakeRunalyzeMcpServer.capturedAuthorizations().stream()
                .allMatch("Bearer test-token"::equals));
        assertTrue(FakeRunalyzeMcpServer.capturedBodies().stream()
                .anyMatch(body -> body.contains("\"method\":\"tools/call\"")
                        && body.contains("\"name\":\"get_sleep_summary\"")
                        && body.contains("\"start_date\":\"2026-12-29\"")));
    }

    @Test
    void listsAdvertisedToolContractsFromCapturedToolsListFixture() {
        RunalyzeMcpClient client = newClient("test-token");

        List<McpToolContract> contracts = client.listTools();

        assertTrue(FakeRunalyzeMcpServer.capturedBodies().stream()
                .anyMatch(body -> body.contains("\"method\":\"initialize\"")));
        assertTrue(FakeRunalyzeMcpServer.capturedAuthorizations().stream()
                .allMatch("Bearer test-token"::equals));
        JsonNode fixture = FakeRunalyzeMcpServer.fixture("tools-list.json").get("tools");
        assertEquals(fixture.size(), contracts.size());
        for (JsonNode expectedTool : fixture) {
            McpToolContract contract = contracts.stream()
                    .filter(candidate -> candidate.name().equals(expectedTool.get("name").asString()))
                    .findFirst()
                    .orElseThrow();
            assertEquals(expectedTool.get("description").asString(), contract.description());
            assertEquals(expectedTool.get("inputSchema"),
                    MAPPER.valueToTree(contract.inputSchema()));
        }
        assertTrue(contracts.stream().map(McpToolContract::name).toList().containsAll(
                List.of("get_sleep_summary", "get_hrv_trend", "get_calculations", "get_activities")));
        assertTrue(contracts.stream().allMatch(contract -> contract.outputSchema() == null));
    }

    @Test
    void turnsAuthenticationFailuresIntoSanitisedClientErrors() {
        FakeRunalyzeMcpServer.setFailure(FakeRunalyzeMcpServer.Failure.AUTH);
        RunalyzeMcpClient client = newClient("test-token");

        McpClientException exception = assertThrows(
                McpClientException.class, () -> client.callTool("get_sleep_summary", Map.of()));

        assertEquals("Runalyze MCP authentication failed", exception.getMessage());
        assertFalse(exception.getMessage().contains("test-token"));
        assertFalse(exception.getMessage().contains("secret-auth-body"));
    }

    @Test
    void turnsProtocolErrorsIntoSanitisedClientErrors() {
        FakeRunalyzeMcpServer.setFailure(FakeRunalyzeMcpServer.Failure.PROTOCOL_ERROR);
        RunalyzeMcpClient client = newClient("test-token");

        McpClientException exception = assertThrows(
                McpClientException.class, () -> client.callTool("get_sleep_summary", Map.of()));

        assertTrue(exception.getMessage().contains("protocol error"));
        assertFalse(exception.getMessage().contains("secret-protocol-body"));
    }

    @Test
    void turnsToolErrorsIntoSanitisedClientErrors() {
        FakeRunalyzeMcpServer.setFailure(FakeRunalyzeMcpServer.Failure.TOOL_ERROR);
        RunalyzeMcpClient client = newClient("test-token");

        McpClientException exception = assertThrows(
                McpClientException.class, () -> client.callTool("get_sleep_summary", Map.of()));

        assertEquals("Runalyze MCP tool 'get_sleep_summary' returned an error", exception.getMessage());
        assertFalse(exception.getMessage().contains("secret raw health payload"));
    }

    @Test
    void recoversAfterAuthenticationFailureWithFreshSession() {
        FakeRunalyzeMcpServer.setFailure(FakeRunalyzeMcpServer.Failure.AUTH);
        RunalyzeMcpClient client = newClient("test-token");
        assertThrows(McpClientException.class, () -> client.callTool("get_calculations", Map.of()));

        FakeRunalyzeMcpServer.setFailure(FakeRunalyzeMcpServer.Failure.NONE);

        String result = client.callTool("get_calculations", Map.of());
        JsonNode expected = FakeRunalyzeMcpServer.fixture("calculations-response.json");
        assertEquals(expected, MAPPER.readTree(result));
    }

    @Test
    void normalizesBaseUrlAndPathPrefixToMcpEndpoint() {
        String base = FakeRunalyzeMcpServer.url().replace("/mcp", "");
        RunalyzeMcpClient fromBase = new RunalyzeMcpClient(
                base, "test-token", Duration.ofSeconds(5), Duration.ofSeconds(2));
        String result = fromBase.callTool("get_calculations", Map.of());
        assertEquals(FakeRunalyzeMcpServer.fixture("calculations-response.json"), MAPPER.readTree(result));
        assertEquals("/mcp", FakeRunalyzeMcpServer.capturedPaths().get(0));

        FakeRunalyzeMcpServer.reset();
        RunalyzeMcpClient prefixed = new RunalyzeMcpClient(
                base + "/prefix", "test-token", Duration.ofSeconds(5), Duration.ofSeconds(2));
        prefixed.callTool("get_calculations", Map.of());
        assertEquals("/prefix/mcp", FakeRunalyzeMcpServer.capturedPaths().get(0));

        FakeRunalyzeMcpServer.reset();
        RunalyzeMcpClient trailingSlash = new RunalyzeMcpClient(
                base + "/mcp/", "test-token", Duration.ofSeconds(5), Duration.ofSeconds(2));
        trailingSlash.callTool("get_calculations", Map.of());
        assertEquals("/mcp", FakeRunalyzeMcpServer.capturedPaths().get(0));

        FakeRunalyzeMcpServer.reset();
        RunalyzeMcpClient query = new RunalyzeMcpClient(
                base + "/prefix/?tenant=1", "test-token", Duration.ofSeconds(5), Duration.ofSeconds(2));
        query.callTool("get_calculations", Map.of());
        assertEquals("/prefix/mcp", FakeRunalyzeMcpServer.capturedPaths().get(0));
    }

    @Test
    void rejectsInvalidUrlWithoutExposingToken() {
        RunalyzeMcpClient client = new RunalyzeMcpClient(
                "not a url", "secret-token", Duration.ofSeconds(2), Duration.ofSeconds(1));

        McpClientException exception = assertThrows(
                McpClientException.class, () -> client.callTool("get_calculations", Map.of()));

        assertEquals("Runalyze MCP URL is invalid", exception.getMessage());
        assertFalse(exception.getMessage().contains("secret-token"));
    }

    @Test
    void rejectsPlainHttpForNonLoopbackHostsWhenTokenIsConfigured() {
        for (String url : List.of("http://example.com/mcp", "http://127.example.com/mcp")) {
            RunalyzeMcpClient client = new RunalyzeMcpClient(
                    url, "secret-token", Duration.ofSeconds(2), Duration.ofSeconds(1));

            McpClientException exception = assertThrows(
                    McpClientException.class, () -> client.callTool("get_calculations", Map.of()));

            assertEquals("Runalyze MCP URL must use HTTPS for non-loopback hosts", exception.getMessage());
            assertFalse(exception.getMessage().contains("secret-token"));
        }
    }

    @Test
    void turnsUnreachableServerIntoSanitisedClientError() throws Exception {
        int unusedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            unusedPort = socket.getLocalPort();
        }
        RunalyzeMcpClient client = new RunalyzeMcpClient(
                "http://127.0.0.1:" + unusedPort + "/mcp",
                "test-token",
                Duration.ofSeconds(2),
                Duration.ofSeconds(1));

        McpClientException exception = assertThrows(
                McpClientException.class, () -> client.callTool("get_sleep_summary", Map.of()));

        assertFalse(exception.getMessage().contains("test-token"));
        assertTrue(exception.getMessage().startsWith("Runalyze MCP"));
    }

    private RunalyzeMcpClient newClient(String token) {
        return new RunalyzeMcpClient(
                FakeRunalyzeMcpServer.url(),
                token,
                Duration.ofSeconds(5),
                Duration.ofSeconds(2));
    }
}

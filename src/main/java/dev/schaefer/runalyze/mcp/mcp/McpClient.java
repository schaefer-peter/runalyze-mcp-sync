package dev.schaefer.runalyze.mcp.mcp;

import java.util.List;
import java.util.Map;

/**
 * Minimal abstraction for calling tools on an MCP server.
 */
@FunctionalInterface
public interface McpClient {

    /**
     * Invokes an MCP tool via {@code tools/call} and returns its result as JSON text.
     *
     * <p>Implementations return the structured content serialized as JSON when the server
     * provides it, and otherwise the concatenated textual content blocks.
     *
     * @param toolName  name of the MCP tool
     * @param arguments tool arguments, may be {@code null} or empty
     * @return textual tool output
     * @throws McpClientException if the server is unreachable or returns an error
     */
    String callTool(String toolName, Map<String, Object> arguments);

    /**
     * Lists the tool contracts advertised by the server.
     *
     * @return tool contracts, never {@code null}
     * @throws McpClientException if discovery fails
     */
    default List<McpToolContract> listTools() {
        throw new UnsupportedOperationException("Tool discovery is not supported by this client");
    }
}

package dev.schaefer.runalyze.mcp.mcp;

import java.util.Map;

/**
 * Minimal abstraction for calling tools on an MCP server.
 */
@FunctionalInterface
public interface McpClient {

    /**
     * Invokes an MCP tool via {@code tools/call} and returns its textual result.
     *
     * @param toolName  name of the MCP tool
     * @param arguments tool arguments, may be {@code null} or empty
     * @return textual tool output
     * @throws McpClientException if the server is unreachable or returns an error
     */
    String callTool(String toolName, Map<String, Object> arguments);
}

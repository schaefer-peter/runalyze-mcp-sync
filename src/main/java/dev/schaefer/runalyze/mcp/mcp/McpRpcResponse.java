package dev.schaefer.runalyze.mcp.mcp;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * JSON-RPC 2.0 response returned by the MCP server.
 *
 * @param jsonrpc protocol version
 * @param id      identifier of the matching request
 * @param result  tool result, {@code null} when an error occurred
 * @param error   JSON-RPC error, {@code null} on success
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record McpRpcResponse(String jsonrpc, Long id, McpToolResult result, McpRpcError error) {
}

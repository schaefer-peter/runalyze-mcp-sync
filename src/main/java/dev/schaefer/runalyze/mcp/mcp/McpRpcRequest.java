package dev.schaefer.runalyze.mcp.mcp;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * JSON-RPC 2.0 request sent to the MCP server.
 *
 * @param jsonrpc protocol version, always {@code 2.0}
 * @param id      request identifier
 * @param method  JSON-RPC method, e.g. {@code tools/call}
 * @param params  method parameters
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record McpRpcRequest(String jsonrpc, Long id, String method, McpCallParams params) {
}

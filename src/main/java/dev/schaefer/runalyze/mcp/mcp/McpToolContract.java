package dev.schaefer.runalyze.mcp.mcp;

import java.util.Map;

/**
 * Tool metadata advertised by an MCP server.
 *
 * @param name         tool name
 * @param description  human-readable tool description
 * @param inputSchema  JSON schema for tool arguments, may be {@code null}
 * @param outputSchema JSON schema for structured tool output, may be {@code null}
 */
public record McpToolContract(
        String name,
        String description,
        Map<String, Object> inputSchema,
        Map<String, Object> outputSchema) {
}
